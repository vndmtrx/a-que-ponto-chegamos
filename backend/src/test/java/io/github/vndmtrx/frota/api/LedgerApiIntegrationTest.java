package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.TestcontainersConfiguration;
import io.github.vndmtrx.frota.api.dto.AuthTokenResponse;
import io.github.vndmtrx.frota.api.dto.CondutorResponse;
import io.github.vndmtrx.frota.api.dto.SaidaRegistradaResponse;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoResponse;
import io.github.vndmtrx.frota.infrastructure.MutableClock;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LedgerApiIntegrationTest {

	private static final UUID CONDUTOR_OK_ID = UUID.fromString("22222222-2222-4222-8222-222222222201");
	private static final UUID VEICULO_INATIVO_SEED = UUID.fromString("550e8400-e29b-41d4-a716-446655440001");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private MutableClock mutableClock;

	@Autowired
	private CondutorJpaRepository condutorRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@AfterEach
	void tearDown() {
		mutableClock.reset();
	}

	private String login(String usuario) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"usuario\":\"" + usuario + "\",\"senha\":\"senha123\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return jsonMapper.readValue(res.getResponse().getContentAsString(), AuthTokenResponse.class).accessToken();
	}

	private VeiculoGestaoResponse criarVeiculoAtivo(String gestaoToken, String placa) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/gestao/veiculos")
						.header("Authorization", "Bearer " + gestaoToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"placa":"%s","modelo":"Fiat Argo 1.0","setor":"Unidade Sul"}
								""".formatted(placa)))
				.andExpect(status().isCreated())
				.andReturn();
		return jsonMapper.readValue(res.getResponse().getContentAsString(), VeiculoGestaoResponse.class);
	}

	@Test
	void deveConsultarEstadoComHateoasEExecutarCicloCompletoComIdempotenciaEAutoFechamento() throws Exception {
		String servidorToken = login("condutor.ok");
		String gestaoToken = login("gestao.frota");
		VeiculoGestaoResponse veiculo = criarVeiculoAtivo(gestaoToken, "API-1A01");
		UUID veiculoId = veiculo.veiculoId();

		// Veículo inativo expõe apenas self e bloqueia lançamentos
		mockMvc.perform(get("/api/v1/veiculos/" + VEICULO_INATIVO_SEED)
						.header("Authorization", "Bearer " + servidorToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INATIVO"))
				.andExpect(jsonPath("$._links.self.method").value("GET"))
				.andExpect(jsonPath("$._links", not(hasKey("registrar-saida"))));

		mockMvc.perform(post("/api/v1/veiculos/" + VEICULO_INATIVO_SEED + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Sede","hodometro":87450,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(CONDUTOR_OK_ID)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(header().string("Content-Type", containsString("application/problem+json")))
				.andExpect(jsonPath("$.errorCode").value("VEICULO_INATIVO"));

		// Consulta condutores públicos
		mockMvc.perform(get("/api/v1/condutores")
						.header("Authorization", "Bearer " + servidorToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].condutorId").exists());

		// Estado livre: sem registrar-chegada
		mockMvc.perform(get("/api/v1/veiculos/" + veiculoId)
						.header("Authorization", "Bearer " + servidorToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.viagemAberta").value(false))
				.andExpect(jsonPath("$._links.registrar-saida.method").value("POST"))
				.andExpect(jsonPath("$._links", not(hasKey("registrar-chegada"))));

		// Chegada sem viagem aberta -> 422 CHEGADA_SEM_VIAGEM_ABERTA
		mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/chegadas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"hodometro":10,"telemetriaGps":{"status":"NEGADA"}}
								"""))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.errorCode").value("CHEGADA_SEM_VIAGEM_ABERTA"))
				.andExpect(jsonPath("$.detail", containsString("Setor de Gestão da Frota")));

		// Saída com Idempotency-Key + replay + conflito
		String idemKey = "idem-" + UUID.randomUUID();
		String saidaJson = """
				{"condutorHabilitadoId":"%s","referenciaReserva":null,"origem":"Garagem Central","destinoPrevisto":"Unidade Sul","hodometro":100,"telemetriaGps":{"status":"CAPTURADA","latitude":-23.55,"longitude":-46.63,"accuracyMeters":12.0}}
				""".formatted(CONDUTOR_OK_ID);

		MvcResult saida1Res = mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", idemKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content(saidaJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.autoFechamentoAplicado").value(false))
				.andReturn();
		SaidaRegistradaResponse saida1 = jsonMapper.readValue(saida1Res.getResponse().getContentAsString(), SaidaRegistradaResponse.class);

		// Replay idêntico
		MvcResult replayRes = mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", idemKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content(saidaJson))
				.andExpect(status().isCreated())
				.andReturn();
		SaidaRegistradaResponse replay = jsonMapper.readValue(replayRes.getResponse().getContentAsString(), SaidaRegistradaResponse.class);
		assertThat(replay.eventoId()).isEqualTo(saida1.eventoId());

		// Conflito com mesma Idempotency-Key alterando apenas campo de payload não-domínio (destinoPrevisto)
		mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", idemKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","referenciaReserva":null,"origem":"Garagem Central","destinoPrevisto":"Outro Destino","hodometro":100,"telemetriaGps":{"status":"CAPTURADA","latitude":-23.55,"longitude":-46.63,"accuracyMeters":12.0}}
								""".formatted(CONDUTOR_OK_ID)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.errorCode").value("IDEMPOTENCY_CONFLICT"));

		// Estado com viagem aberta inclui registrar-chegada E registrar-saida
		mockMvc.perform(get("/api/v1/veiculos/" + veiculoId)
						.header("Authorization", "Bearer " + servidorToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.viagemAberta").value(true))
				.andExpect(jsonPath("$._links.registrar-chegada.method").value("POST"))
				.andExpect(jsonPath("$._links.registrar-saida.method").value("POST"));

		// Auto-fechamento em nova saída
		mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","referenciaReserva":"RES-101","origem":"Sede","destinoPrevisto":"Filial","hodometro":140,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(CONDUTOR_OK_ID)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.autoFechamentoAplicado").value(true));

		// Chegada manual com GPS NEGADA
		mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/chegadas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"hodometro":180,"observacao":"Sem intercorrências","telemetriaGps":{"status":"NEGADA"}}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.divergenciaHodometroDetectada").value(false));

		// Abastecimentos (dentro da tolerância e com discrepância)
		mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/abastecimentos")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"hodometro":200,"litros":33.33,"precoPorLitro":6.00,"valorTotal":200.00,"posto":"Posto Central","telemetriaGps":{"status":"INDISPONIVEL"}}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.divergenciaAritmeticaDetectada").value(false));

		mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/abastecimentos")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"hodometro":210,"litros":40.00,"precoPorLitro":5.89,"valorTotal":350.00,"posto":"Posto Sul","telemetriaGps":{"status":"INDISPONIVEL"}}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.divergenciaAritmeticaDetectada").value(true));

		// Pedágio sem hodômetro
		mockMvc.perform(post("/api/v1/veiculos/" + veiculoId + "/pedagios")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"valorPago":14.80,"praca":"BR-050 Km 42","telemetriaGps":{"status":"INDISPONIVEL"}}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tipoEvento").value("PEDAGIO"))
				.andExpect(jsonPath("$.hodometro").isEmpty());

		// Trigger de imutabilidade no banco deve impedir UPDATE/DELETE em ledger_eventos
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE ledger_eventos SET hodometro = 999 WHERE id = ?",
				saida1.eventoId()
		)).hasMessageContaining("append-only");
	}

	@Test
	void deveBloquearEDesabilitarCnhVencidaEmRequiresNewETratarVencimentoEmTransito() throws Exception {
		String gestaoToken = login("gestao.frota");
		String servidorToken = login("condutor.ok");
		VeiculoGestaoResponse veiculo = criarVeiculoAtivo(gestaoToken, "CNH-2B02");

		// Cria condutor com CNH vencida em 2026-12-24 (válida até 2026-12-23)
		MvcResult condutorRes = mockMvc.perform(post("/api/v1/gestao/condutores")
						.header("Authorization", "Bearer " + gestaoToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"nome":"Teste CNH Expirada","matriculaCorporativa":"cnh.exp.%s","validadeCnh":"2026-12-23"}
								""".formatted(UUID.randomUUID().toString().substring(0, 8))))
				.andExpect(status().isCreated())
				.andReturn();
		CondutorResponse condExpirado = jsonMapper.readValue(condutorRes.getResponse().getContentAsString(), CondutorResponse.class);

		// Tentativa de saída bloqueia com 422 CNH_EXPIRADA e desabilita em REQUIRES_NEW
		mockMvc.perform(post("/api/v1/veiculos/" + veiculo.veiculoId() + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","origem":"Patio","destinoPrevisto":"Centro","hodometro":50,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(condExpirado.condutorId())))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.errorCode").value("CNH_EXPIRADA"));

		assertThat(condutorRepository.findById(condExpirado.condutorId()).orElseThrow().isHabilitado()).isFalse();

		// Segunda tentativa com perfil já desabilitado continua retornando 422 CNH_EXPIRADA
		mockMvc.perform(post("/api/v1/veiculos/" + veiculo.veiculoId() + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","origem":"Patio","destinoPrevisto":"Centro","hodometro":50,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(condExpirado.condutorId())))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.errorCode").value("CNH_EXPIRADA"));

		// Condutor com CNH válida hoje (2026-12-24) sai e vence no dia seguinte
		MvcResult transitoRes = mockMvc.perform(post("/api/v1/gestao/condutores")
						.header("Authorization", "Bearer " + gestaoToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"nome":"Teste Transito","matriculaCorporativa":"cnh.trn.%s","validadeCnh":"2026-12-24"}
								""".formatted(UUID.randomUUID().toString().substring(0, 8))))
				.andExpect(status().isCreated())
				.andReturn();
		CondutorResponse condTransito = jsonMapper.readValue(transitoRes.getResponse().getContentAsString(), CondutorResponse.class);

		mockMvc.perform(post("/api/v1/veiculos/" + veiculo.veiculoId() + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","origem":"Patio","destinoPrevisto":"Viagem","hodometro":100,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(condTransito.condutorId())))
				.andExpect(status().isCreated());

		mutableClock.setInstant(Instant.parse("2026-12-25T10:00:00Z"));
		String novoTokenDiaSeguinte = login("condutor.ok");
		mockMvc.perform(post("/api/v1/veiculos/" + veiculo.veiculoId() + "/chegadas")
						.header("Authorization", "Bearer " + novoTokenDiaSeguinte)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"hodometro":190,"telemetriaGps":{"status":"INDISPONIVEL"}}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.alertaCnhVencidaEmTransito").value(true));

		assertThat(condutorRepository.findById(condTransito.condutorId()).orElseThrow().isHabilitado()).isFalse();
	}

	@Test
	void deveRetornar404ParaVeiculoInexistenteE422SemIdempotencyKey() throws Exception {
		String token = login("condutor.ok");
		UUID randomId = UUID.randomUUID();

		mockMvc.perform(get("/api/v1/veiculos/" + randomId)
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.errorCode").value("VEICULO_NAO_ENCONTRADO"));

		mockMvc.perform(post("/api/v1/veiculos/" + randomId + "/pedagios")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"valorPago":10.00,"praca":"Km 10","telemetriaGps":{"status":"INDISPONIVEL"}}
								"""))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.errorCode").value("VALIDACAO_ENTRADA"));
	}
}
