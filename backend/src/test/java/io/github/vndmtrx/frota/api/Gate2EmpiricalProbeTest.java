package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.TestcontainersConfiguration;
import io.github.vndmtrx.frota.api.dto.AbastecimentoRegistradoResponse;
import io.github.vndmtrx.frota.api.dto.AuditoriaEventoPage;
import io.github.vndmtrx.frota.api.dto.AuthTokenResponse;
import io.github.vndmtrx.frota.api.dto.CondutorResponse;
import io.github.vndmtrx.frota.api.dto.ProblemDetailResponse;
import io.github.vndmtrx.frota.api.dto.SaidaRegistradaResponse;
import io.github.vndmtrx.frota.api.dto.VeiculoEstadoResponse;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoResponse;
import io.github.vndmtrx.frota.infrastructure.MutableClock;
import io.github.vndmtrx.frota.infrastructure.persistence.AlertaAuditoriaJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoJpaRepository;
import io.github.vndmtrx.frota.security.StubLdapAuthAdapter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class Gate2EmpiricalProbeTest {

	private static final UUID CONDUTOR_OK_ID = UUID.fromString("22222222-2222-4222-8222-222222222201");

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private MutableClock mutableClock;

	@Autowired
	private StubLdapAuthAdapter stubLdapAuthAdapter;

	@Autowired
	private LedgerEventoJpaRepository ledgerRepository;

	@Autowired
	private AlertaAuditoriaJpaRepository alertaRepository;

	@Autowired
	private CondutorJpaRepository condutorRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private final HttpClient http = HttpClient.newHttpClient();

	@AfterEach
	void tearDown() {
		mutableClock.reset();
		stubLdapAuthAdapter.setDisponivel(true);
	}

	private String baseUrl() {
		return "http://127.0.0.1:" + port;
	}

	private HttpResponse<String> post(String path, String bearer, String idemKey, String json) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl() + path))
				.header("Content-Type", "application/json")
				.header("Accept", "application/json, application/hal+json, application/problem+json");
		if (bearer != null) {
			b.header("Authorization", "Bearer " + bearer);
		}
		if (idemKey != null) {
			b.header("Idempotency-Key", idemKey);
		}
		return http.send(b.POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> patch(String path, String bearer, String json) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl() + path))
				.header("Content-Type", "application/json")
				.header("Accept", "application/json, application/problem+json");
		if (bearer != null) {
			b.header("Authorization", "Bearer " + bearer);
		}
		return http.send(b.method("PATCH", HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> get(String path, String bearer) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl() + path))
				.header("Accept", "application/json, application/hal+json, application/problem+json, text/csv");
		if (bearer != null) {
			b.header("Authorization", "Bearer " + bearer);
		}
		return http.send(b.GET().build(), HttpResponse.BodyHandlers.ofString());
	}

	private AuthTokenResponse login(String usuario) throws Exception {
		HttpResponse<String> res = post("/api/v1/auth/login", null, null,
				"{\"usuario\":\"" + usuario + "\",\"senha\":\"senha123\"}");
		assertThat(res.statusCode()).isEqualTo(200);
		return jsonMapper.readValue(res.body(), AuthTokenResponse.class);
	}

	private UUID criarVeiculoAtivo(String gestaoToken, String placa) throws Exception {
		HttpResponse<String> res = post("/api/v1/gestao/veiculos", gestaoToken, null,
				"""
				{"placa":"%s","modelo":"Fiat Strada","setor":"Patio Teste"}
				""".formatted(placa));
		assertThat(res.statusCode()).isEqualTo(201);
		return jsonMapper.readValue(res.body(), VeiculoGestaoResponse.class).veiculoId();
	}

	private <T> List<T> runConcurrently(List<Callable<T>> tasks) throws Exception {
		CyclicBarrier barrier = new CyclicBarrier(tasks.size());
		try (ExecutorService pool = Executors.newFixedThreadPool(tasks.size())) {
			List<Future<T>> futures = new ArrayList<>();
			for (Callable<T> task : tasks) {
				futures.add(pool.submit(() -> {
					barrier.await();
					return task.call();
				}));
			}
			List<T> results = new ArrayList<>();
			for (Future<T> f : futures) {
				results.add(f.get());
			}
			return results;
		}
	}

	// =========================================================================
	// PROBE 1: Concurrent Idempotency-Key & Concurrent Vehicle Writes
	// =========================================================================

	@Test
	void probe1a_parallelSameIdempotencyKeySamePayloadMustReplay201WithoutDuplicates() throws Exception {
		String gestaoToken = login("gestao.frota").accessToken();
		String servidorToken = login("condutor.ok").accessToken();
		UUID veiculoId = criarVeiculoAtivo(gestaoToken, "PRB-1A01");

		String idemKey = UUID.randomUUID().toString();
		String payload = """
				{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Sede","hodometro":100,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID);

		List<HttpResponse<String>> responses = runConcurrently(List.of(
				() -> post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken, idemKey, payload),
				() -> post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken, idemKey, payload),
				() -> post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken, idemKey, payload),
				() -> post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken, idemKey, payload)
		));

		assertThat(responses).allSatisfy(r -> assertThat(r.statusCode()).isEqualTo(201));
		Set<UUID> eventoIds = responses.stream()
				.map(r -> jsonMapper.readValue(r.body(), SaidaRegistradaResponse.class).eventoId())
				.collect(Collectors.toSet());
		assertThat(eventoIds).hasSize(1);

		List<LedgerEventoEntity> eventos = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId);
		assertThat(eventos).hasSize(1);
		assertThat(eventos.getFirst().getTipoEvento()).isEqualTo("SAIDA");
	}

	@Test
	void probe1b_parallelSameIdempotencyKeyDifferentPayloadMustReturnOne201AndOne409() throws Exception {
		String gestaoToken = login("gestao.frota").accessToken();
		String servidorToken = login("condutor.ok").accessToken();
		UUID veiculoId = criarVeiculoAtivo(gestaoToken, "PRB-1B02");

		String idemKey = UUID.randomUUID().toString();
		String payload1 = """
				{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Destino A","hodometro":100,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID);
		String payload2 = """
				{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Destino B","hodometro":100,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID);

		List<HttpResponse<String>> responses = runConcurrently(List.of(
				() -> post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken, idemKey, payload1),
				() -> post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken, idemKey, payload2)
		));

		List<Integer> statuses = responses.stream().map(HttpResponse::statusCode).sorted().toList();
		assertThat(statuses).containsExactly(201, 409);

		HttpResponse<String> conflict = responses.stream().filter(r -> r.statusCode() == 409).findFirst().orElseThrow();
		ProblemDetailResponse problem = jsonMapper.readValue(conflict.body(), ProblemDetailResponse.class);
		assertThat(problem.errorCode().name()).isEqualTo("IDEMPOTENCY_CONFLICT");

		List<LedgerEventoEntity> eventos = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId);
		assertThat(eventos).hasSize(1);
	}

	@Test
	void probe1c_parallelDifferentIdempotencyKeysMustSerializeAndTriggerAutoFechamento() throws Exception {
		String gestaoToken = login("gestao.frota").accessToken();
		String servidorToken = login("condutor.ok").accessToken();
		UUID veiculoId = criarVeiculoAtivo(gestaoToken, "PRB-1C03");

		String payload1 = """
				{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Sede 1","hodometro":200,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID);
		String payload2 = """
				{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Sede 2","hodometro":200,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID);

		List<HttpResponse<String>> responses = runConcurrently(List.of(
				() -> post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken, UUID.randomUUID().toString(), payload1),
				() -> post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken, UUID.randomUUID().toString(), payload2)
		));

		assertThat(responses).allSatisfy(r -> assertThat(r.statusCode()).isEqualTo(201));
		List<Boolean> autoFlags = responses.stream()
				.map(r -> jsonMapper.readValue(r.body(), SaidaRegistradaResponse.class).autoFechamentoAplicado())
				.sorted()
				.toList();
		assertThat(autoFlags).containsExactly(false, true);

		List<LedgerEventoEntity> eventos = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId);
		assertThat(eventos).extracting(LedgerEventoEntity::getTipoEvento)
				.containsExactly("SAIDA", "CHEGADA", "SAIDA");
		assertThat(eventos.get(1).getOrigemChegada()).isEqualTo("AUTOMATICA_POR_NOVA_SAIDA");
	}

	@Test
	void probe1d_parallelSameIdempotencyKeyAcrossDifferentVehiclesMustConflictCleanly() throws Exception {
		String gestaoToken = login("gestao.frota").accessToken();
		String servidorToken = login("condutor.ok").accessToken();
		UUID v1 = criarVeiculoAtivo(gestaoToken, "PRB-1D01");
		UUID v2 = criarVeiculoAtivo(gestaoToken, "PRB-1D02");

		String sharedKey = UUID.randomUUID().toString();
		String payload = """
				{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Sede","hodometro":100,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID);

		List<HttpResponse<String>> responses = runConcurrently(List.of(
				() -> post("/api/v1/veiculos/" + v1 + "/saidas", servidorToken, sharedKey, payload),
				() -> post("/api/v1/veiculos/" + v2 + "/saidas", servidorToken, sharedKey, payload)
		));

		List<Integer> statuses = responses.stream().map(HttpResponse::statusCode).sorted().toList();
		assertThat(statuses).containsExactly(201, 409);
	}

	// =========================================================================
	// PROBE 2: PostgreSQL Append-Only Trigger (UPDATE & DELETE)
	// =========================================================================

	@Test
	void probe2_postgresTriggerMustRejectUpdateAndDeleteOnLedgerEventos() throws Exception {
		String gestaoToken = login("gestao.frota").accessToken();
		String servidorToken = login("condutor.ok").accessToken();
		UUID veiculoId = criarVeiculoAtivo(gestaoToken, "PRB-2A01");

		HttpResponse<String> saidaRes = post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken,
				UUID.randomUUID().toString(),
				"""
				{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Sede","hodometro":500,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID));
		assertThat(saidaRes.statusCode()).isEqualTo(201);
		UUID eventoId = jsonMapper.readValue(saidaRes.body(), SaidaRegistradaResponse.class).eventoId();

		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE ledger_eventos SET hodometro = 999 WHERE id = ?", eventoId))
				.hasMessageContaining("append-only");

		assertThatThrownBy(() -> jdbcTemplate.update(
				"DELETE FROM ledger_eventos WHERE id = ?", eventoId))
				.hasMessageContaining("append-only");
	}

	// =========================================================================
	// PROBE 3: Auth / Refresh Token Reuse / Concurrent Refresh / Expiry / RBAC
	// =========================================================================

	@Test
	void probe3_authExpiryReuseLogoutRbacAndConcurrentRefresh() throws Exception {
		// 3A. Expired JWT -> 401 TOKEN_EXPIRADO at exact boundary (15m = 900s -> exp == clock.instant())
		AuthTokenResponse tokens = login("condutor.ok");
		mutableClock.advanceBy(Duration.ofSeconds(900));
		HttpResponse<String> expiredRes = get("/api/v1/veiculos/550e8400-e29b-41d4-a716-446655440000", tokens.accessToken());
		assertThat(expiredRes.statusCode()).isEqualTo(401);
		assertThat(jsonMapper.readValue(expiredRes.body(), ProblemDetailResponse.class).errorCode().name())
				.isEqualTo("TOKEN_EXPIRADO");
		mutableClock.reset();

		// 3B. ROLE_SERVIDOR on /api/v1/gestao/** -> 403
		AuthTokenResponse servidor = login("condutor.ok");
		assertThat(get("/api/v1/gestao/veiculos", servidor.accessToken()).statusCode()).isEqualTo(403);
		assertThat(get("/api/v1/gestao/condutores", servidor.accessToken()).statusCode()).isEqualTo(403);
		assertThat(get("/api/v1/gestao/auditoria/eventos", servidor.accessToken()).statusCode()).isEqualTo(403);
		assertThat(get("/api/v1/gestao/auditoria/eventos/export", servidor.accessToken()).statusCode()).isEqualTo(403);

		// 3C. Refresh rotation + reuse revokes family including newer token
		AuthTokenResponse rotated = jsonMapper.readValue(
				post("/api/v1/auth/refresh", null, null, "{\"refreshToken\":\"" + servidor.refreshToken() + "\"}").body(),
				AuthTokenResponse.class
		);
		HttpResponse<String> reuseRes = post("/api/v1/auth/refresh", null, null,
				"{\"refreshToken\":\"" + servidor.refreshToken() + "\"}");
		assertThat(reuseRes.statusCode()).isEqualTo(401);
		assertThat(jsonMapper.readValue(reuseRes.body(), ProblemDetailResponse.class).errorCode().name())
				.isEqualTo("REFRESH_TOKEN_REUSE_DETECTED");

		HttpResponse<String> newerAfterReuse = post("/api/v1/auth/refresh", null, null,
				"{\"refreshToken\":\"" + rotated.refreshToken() + "\"}");
		assertThat(newerAfterReuse.statusCode()).isEqualTo(401);

		// 3D. Logout without Bearer -> 401; with Bearer -> 204 and revokes family
		AuthTokenResponse fresh = login("condutor.ok");
		HttpResponse<String> logoutNoAuth = post("/api/v1/auth/logout", null, null,
				"{\"refreshToken\":\"" + fresh.refreshToken() + "\"}");
		assertThat(logoutNoAuth.statusCode()).isEqualTo(401);

		HttpResponse<String> logoutOk = post("/api/v1/auth/logout", fresh.accessToken(), null,
				"{\"refreshToken\":\"" + fresh.refreshToken() + "\"}");
		assertThat(logoutOk.statusCode()).isEqualTo(204);

		HttpResponse<String> refreshAfterLogout = post("/api/v1/auth/refresh", null, null,
				"{\"refreshToken\":\"" + fresh.refreshToken() + "\"}");
		assertThat(refreshAfterLogout.statusCode()).isEqualTo(401);
	}

	// =========================================================================
	// PROBE 4: Abastecimento Arithmetic Tolerance Boundary (R$ 0,05)
	// =========================================================================

	@Test
	void probe4_abastecimentoExactToleranceBoundary005vs006() throws Exception {
		String gestaoToken = login("gestao.frota").accessToken();
		String servidorToken = login("condutor.ok").accessToken();
		UUID veiculoId = criarVeiculoAtivo(gestaoToken, "PRB-4A01");

		// 10 * 6.00 = 60.00 vs 60.05 -> diff 5 centavos -> NO alert
		HttpResponse<String> r1 = post("/api/v1/veiculos/" + veiculoId + "/abastecimentos", servidorToken,
				UUID.randomUUID().toString(),
				"""
				{"hodometro":100,"litros":10.00,"precoPorLitro":6.00,"valorTotal":60.05,"posto":"Posto A","telemetriaGps":{"status":"INDISPONIVEL"}}
				""");
		assertThat(r1.statusCode()).isEqualTo(201);
		assertThat(jsonMapper.readValue(r1.body(), AbastecimentoRegistradoResponse.class).divergenciaAritmeticaDetectada())
				.isFalse();

		// 10 * 6.01 = 60.10 vs 60.15 -> diff 5 centavos -> NO alert
		HttpResponse<String> r2 = post("/api/v1/veiculos/" + veiculoId + "/abastecimentos", servidorToken,
				UUID.randomUUID().toString(),
				"""
				{"hodometro":110,"litros":10.00,"precoPorLitro":6.01,"valorTotal":60.15,"posto":"Posto B","telemetriaGps":{"status":"INDISPONIVEL"}}
				""");
		assertThat(r2.statusCode()).isEqualTo(201);
		assertThat(jsonMapper.readValue(r2.body(), AbastecimentoRegistradoResponse.class).divergenciaAritmeticaDetectada())
				.isFalse();

		// 10 * 6.00 = 60.00 vs 59.95 -> diff 5 centavos -> NO alert
		HttpResponse<String> r3 = post("/api/v1/veiculos/" + veiculoId + "/abastecimentos", servidorToken,
				UUID.randomUUID().toString(),
				"""
				{"hodometro":120,"litros":10.00,"precoPorLitro":6.00,"valorTotal":59.95,"posto":"Posto C","telemetriaGps":{"status":"INDISPONIVEL"}}
				""");
		assertThat(r3.statusCode()).isEqualTo(201);
		assertThat(jsonMapper.readValue(r3.body(), AbastecimentoRegistradoResponse.class).divergenciaAritmeticaDetectada())
				.isFalse();

		// 10 * 6.00 = 60.00 vs 60.06 -> diff 6 centavos -> ALERT generated
		HttpResponse<String> r4 = post("/api/v1/veiculos/" + veiculoId + "/abastecimentos", servidorToken,
				UUID.randomUUID().toString(),
				"""
				{"hodometro":130,"litros":10.00,"precoPorLitro":6.00,"valorTotal":60.06,"posto":"Posto D","telemetriaGps":{"status":"INDISPONIVEL"}}
				""");
		assertThat(r4.statusCode()).isEqualTo(201);
		assertThat(jsonMapper.readValue(r4.body(), AbastecimentoRegistradoResponse.class).divergenciaAritmeticaDetectada())
				.isTrue();

		long alertCount = alertaRepository.findAll().stream()
				.filter(a -> a.getVeiculoId().equals(veiculoId))
				.filter(a -> "DISCREPANCIA_ARITMETICA_ABASTECIMENTO".equals(a.getTipoAlerta()))
				.count();
		assertThat(alertCount).isEqualTo(1);
	}

	// =========================================================================
	// PROBE 5: OpenAPI / RFC 9457 / RNF-07 Privacy
	// =========================================================================

	@Test
	void probe5_cnhExpiradaDisablesDbAndRnf07PrivacyAndNoInternalTipoEvento() throws Exception {
		String gestaoToken = login("gestao.frota").accessToken();
		String servidorToken = login("condutor.ok").accessToken();
		UUID veiculoId = criarVeiculoAtivo(gestaoToken, "PRB-5A01");

		// CNH_EXPIRADA disables condutor in DB even though HTTP returns 422
		HttpResponse<String> condRes = post("/api/v1/gestao/condutores", gestaoToken, null,
				"""
				{"nome":"Condutor Expirado Probe","matriculaCorporativa":"exp.prb.%s","validadeCnh":"2026-12-23"}
				""".formatted(UUID.randomUUID().toString().substring(0, 8)));
		assertThat(condRes.statusCode()).isEqualTo(201);
		UUID condExpId = jsonMapper.readValue(condRes.body(), CondutorResponse.class).condutorId();

		HttpResponse<String> cnhFail = post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken,
				UUID.randomUUID().toString(),
				"""
				{"condutorHabilitadoId":"%s","origem":"Patio","destinoPrevisto":"Centro","hodometro":50,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(condExpId));
		assertThat(cnhFail.statusCode()).isEqualTo(422);
		assertThat(condutorRepository.findById(condExpId).orElseThrow().isHabilitado()).isFalse();

		// Saída 1 (150000 km) -> Saída 2 (15120 km) -> auto-fechamento + DIVERGENCIA_HODOMETRO
		HttpResponse<String> s1 = post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken,
				UUID.randomUUID().toString(),
				"""
				{"condutorHabilitadoId":"%s","origem":"Patio","destinoPrevisto":"Centro","hodometro":150000,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID));
		assertThat(s1.statusCode()).isEqualTo(201);

		HttpResponse<String> s2 = post("/api/v1/veiculos/" + veiculoId + "/saidas", servidorToken,
				UUID.randomUUID().toString(),
				"""
				{"condutorHabilitadoId":"%s","origem":"Centro","destinoPrevisto":"Sede","hodometro":15120,"telemetriaGps":{"status":"INDISPONIVEL"}}
				""".formatted(CONDUTOR_OK_ID));
		assertThat(s2.statusCode()).isEqualTo(201);
		assertThat(jsonMapper.readValue(s2.body(), SaidaRegistradaResponse.class).autoFechamentoAplicado()).isTrue();
		assertThat(jsonMapper.readValue(s2.body(), SaidaRegistradaResponse.class).divergenciaHodometroDetectada()).isTrue();

		// RNF-07 Privacy on GET /veiculos/{id}
		HttpResponse<String> qrRes = get("/api/v1/veiculos/" + veiculoId, servidorToken);
		assertThat(qrRes.statusCode()).isEqualTo(200);
		assertThat(qrRes.body()).doesNotContain("Maria Silva");
		assertThat(qrRes.body()).doesNotContain("condutor.ok");
		assertThat(qrRes.body()).doesNotContain("DIVERGENCIA");
		assertThat(qrRes.body()).doesNotContain("FECHAMENTO_AUTOMATICO");
		VeiculoEstadoResponse estado = jsonMapper.readValue(qrRes.body(), VeiculoEstadoResponse.class);
		assertThat(estado.viagemAberta()).isTrue();
		assertThat(estado.links().keySet()).containsExactlyInAnyOrder(
				"self", "registrar-chegada", "registrar-saida", "registrar-abastecimento", "registrar-pedagio"
		);

		// Auditoria & Export never emit DIVERGENCIA_HODOMETRO
		HttpResponse<String> audRes = get("/api/v1/gestao/auditoria/eventos?veiculoId=" + veiculoId, gestaoToken);
		assertThat(audRes.statusCode()).isEqualTo(200);
		assertThat(audRes.body()).doesNotContain("\"DIVERGENCIA_HODOMETRO\"");
		AuditoriaEventoPage page = jsonMapper.readValue(audRes.body(), AuditoriaEventoPage.class);
		assertThat(page.content()).allSatisfy(ev ->
				assertThat(ev.tipoEvento().name()).isIn("SAIDA", "CHEGADA", "ABASTECIMENTO", "PEDAGIO", "RETIFICACAO")
		);

		HttpResponse<String> csvRes = get("/api/v1/gestao/auditoria/eventos/export?veiculoId=" + veiculoId, gestaoToken);
		assertThat(csvRes.statusCode()).isEqualTo(200);
		assertThat(csvRes.body()).doesNotContain("DIVERGENCIA_HODOMETRO");

		// Invalid tipoEvento=DIVERGENCIA_HODOMETRO rejected with 422
		HttpResponse<String> badTipo = get("/api/v1/gestao/auditoria/eventos?tipoEvento=DIVERGENCIA_HODOMETRO", gestaoToken);
		assertThat(badTipo.statusCode()).isEqualTo(422);
		assertThat(jsonMapper.readValue(badTipo.body(), ProblemDetailResponse.class).errorCode().name())
				.isEqualTo("VALIDACAO_ENTRADA");

		// Invalid PATCH status -> 422 VALIDACAO_ENTRADA with violations
		HttpResponse<String> badPatch = patch("/api/v1/gestao/veiculos/" + veiculoId, gestaoToken,
				"{\"status\":\"QUEBRADO\"}");
		assertThat(badPatch.statusCode()).isEqualTo(422);
		ProblemDetailResponse patchProblem = jsonMapper.readValue(badPatch.body(), ProblemDetailResponse.class);
		assertThat(patchProblem.errorCode().name()).isEqualTo("VALIDACAO_ENTRADA");
		assertThat(patchProblem.violations()).isNotEmpty();
	}
}
