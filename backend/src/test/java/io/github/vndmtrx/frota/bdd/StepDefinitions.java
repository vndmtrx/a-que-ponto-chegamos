package io.github.vndmtrx.frota.bdd;

import io.cucumber.java.Before;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import io.github.vndmtrx.frota.api.dto.AbastecimentoRegistradoResponse;
import io.github.vndmtrx.frota.api.dto.AtualizarCondutorRequest;
import io.github.vndmtrx.frota.api.dto.AtualizarVeiculoRequest;
import io.github.vndmtrx.frota.api.dto.AuditoriaEventoPage;
import io.github.vndmtrx.frota.api.dto.ChegadaRegistradaResponse;
import io.github.vndmtrx.frota.api.dto.CriarVeiculoRequest;
import io.github.vndmtrx.frota.api.dto.EventoLedgerResumo;
import io.github.vndmtrx.frota.api.dto.ProblemDetailResponse;
import io.github.vndmtrx.frota.api.dto.RegistrarAbastecimentoRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarChegadaRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarPedagioRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarRetificacaoRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarSaidaRequest;
import io.github.vndmtrx.frota.api.dto.SaidaRegistradaResponse;
import io.github.vndmtrx.frota.api.dto.TelemetriaGpsDto;
import io.github.vndmtrx.frota.api.dto.VeiculoEstadoResponse;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoResponse;
import io.github.vndmtrx.frota.infrastructure.MutableClock;
import io.github.vndmtrx.frota.infrastructure.messaging.DestinatarioAlertaPort;
import io.github.vndmtrx.frota.infrastructure.messaging.RabbitMqConfig;
import io.github.vndmtrx.frota.infrastructure.persistence.AlertaAuditoriaEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.AlertaAuditoriaJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoJpaRepository;
import io.github.vndmtrx.frota.security.JwtTokenService;
import io.github.vndmtrx.frota.security.LdapUser;
import io.github.vndmtrx.frota.security.StubLdapAuthAdapter;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public class StepDefinitions {

	private static final UUID VEICULO_ABC_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
	private static final UUID VEICULO_XYZ_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440001");

	private static final Instant DEFAULT_BDD_INSTANT = Instant.parse("2026-12-23T12:00:00Z");

	private record PessoaBdd(
			UUID autorId,
			UUID condutorId,
			String usuario,
			String nome,
			String email,
			List<String> papeis
	) {
		LdapUser toLdapUser() {
			return new LdapUser(autorId, condutorId, usuario, nome, email, papeis);
		}
	}

	@LocalServerPort
	private int port;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private StringRedisTemplate stringRedisTemplate;

	@Autowired
	private AmqpAdmin amqpAdmin;

	@Autowired
	private MutableClock mutableClock;

	@Autowired
	private StubLdapAuthAdapter stubLdapAuthAdapter;

	@Autowired
	private JwtTokenService jwtTokenService;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private LedgerEventoJpaRepository ledgerRepository;

	@Autowired
	private AlertaAuditoriaJpaRepository alertaRepository;

	@Autowired
	private CondutorJpaRepository condutorRepository;

	@Value("${frota.test.mailpit-http-port}")
	private int mailpitHttpPort;

	@Value("${spring.mail.host}")
	private String mailpitHost;

	private final HttpClient httpClient = HttpClient.newHttpClient();

	private final Map<String, UUID> veiculosPorPlaca = new HashMap<>();
	private final Map<String, PessoaBdd> pessoasPorNome = new HashMap<>();
	private final Map<String, UUID> eventosPorAlias = new HashMap<>();
	private final List<UUID> retificacoesEmitidas = new ArrayList<>();

	private UUID veiculoAtualId;
	private String placaAtual;
	private String gpsStatus;
	private HttpResponse<String> lastResponse;
	private String lastSaidaJson;
	private String lastIdempotencyKey;
	private UUID lastEventoCriadoId;
	private UUID lastRetificacaoId;
	private UUID ultimoCondutorViagemId;
	private Instant expectedServerInstant;

	@Before
	public void limparEstadoEntreCenarios() throws Exception {
		mutableClock.setInstant(DEFAULT_BDD_INSTANT);
		stubLdapAuthAdapter.setDisponivel(true);

		try (var conn = stringRedisTemplate.getRequiredConnectionFactory().getConnection()) {
			conn.serverCommands().flushDb();
		}

		amqpAdmin.purgeQueue(RabbitMqConfig.QUEUE_ALERTAS, false);
		limparMailpit();

		jdbcTemplate.execute(
				"TRUNCATE TABLE idempotency_registros, alertas_auditoria, ledger_eventos, condutores, veiculos RESTART IDENTITY CASCADE"
		);

		jdbcTemplate.update("""
				INSERT INTO veiculos (id, placa, modelo, setor, setor_id, status, hodometro_inicial)
				VALUES
				    ('550e8400-e29b-41d4-a716-446655440000', 'ABC-1D23', 'Fiat Strada 1.3', 'Unidade Leste', '33333333-3333-4333-8333-333333333301', 'ATIVO', 42100),
				    ('550e8400-e29b-41d4-a716-446655440001', 'XYZ-9K88', 'Renault Duster 1.6', 'Garagem Central', '33333333-3333-4333-8333-333333333302', 'INATIVO', 87450)
				""");

		jdbcTemplate.update("""
				INSERT INTO condutores (id, nome, matricula_corporativa, email, validade_cnh, habilitado)
				VALUES
				    ('22222222-2222-4222-8222-222222222201', 'Maria Silva', 'condutor.ok', 'condutor.ok@frota.local', '2028-10-15', TRUE),
				    ('22222222-2222-4222-8222-222222222202', 'Roberto Lima', 'condutor.vencido', 'condutor.vencido@frota.local', '2026-11-15', TRUE),
				    ('22222222-2222-4222-8222-222222222203', 'Ana Gestora', 'gestao.frota', 'gestao.frota@frota.local', '2029-05-20', TRUE),
				    ('22222222-2222-4222-8222-222222222204', 'Carlos Souza', 'carlos.souza', 'carlos.souza@frota.local', '2028-12-31', TRUE),
				    ('22222222-2222-4222-8222-222222222205', 'João Pereira', 'joao.pereira', 'joao.pereira@frota.local', '2028-12-31', TRUE)
				""");

		veiculosPorPlaca.clear();
		veiculosPorPlaca.put("ABC-1D23", VEICULO_ABC_ID);
		veiculosPorPlaca.put("XYZ-9K88", VEICULO_XYZ_ID);

		pessoasPorNome.clear();
		registrarPessoa("Maria Silva", "11111111-1111-4111-8111-111111111101", "22222222-2222-4222-8222-222222222201",
				"condutor.ok", "condutor.ok@frota.local", List.of("ROLE_SERVIDOR"));
		registrarPessoa("Roberto Lima", "11111111-1111-4111-8111-111111111102", "22222222-2222-4222-8222-222222222202",
				"condutor.vencido", "condutor.vencido@frota.local", List.of("ROLE_SERVIDOR"));
		registrarPessoa("Ana Gestora", "11111111-1111-4111-8111-111111111103", "22222222-2222-4222-8222-222222222203",
				"gestao.frota", "gestao.frota@frota.local", List.of("ROLE_GESTAO_FROTA"));
		registrarPessoa("Carlos Souza", "11111111-1111-4111-8111-111111111104", "22222222-2222-4222-8222-222222222204",
				"carlos.souza", "carlos.souza@frota.local", List.of("ROLE_SERVIDOR"));
		registrarPessoa("João Pereira", "11111111-1111-4111-8111-111111111105", "22222222-2222-4222-8222-222222222205",
				"joao.pereira", "joao.pereira@frota.local", List.of("ROLE_SERVIDOR"));

		eventosPorAlias.clear();
		retificacoesEmitidas.clear();
		veiculoAtualId = null;
		placaAtual = null;
		gpsStatus = "INDISPONIVEL";
		lastResponse = null;
		lastSaidaJson = null;
		lastIdempotencyKey = null;
		lastEventoCriadoId = null;
		lastRetificacaoId = null;
		ultimoCondutorViagemId = null;
		expectedServerInstant = null;
	}

	private void registrarPessoa(String nome, String autorId, String condutorId, String usuario, String email, List<String> papeis) {
		pessoasPorNome.put(nome, new PessoaBdd(
				UUID.fromString(autorId),
				UUID.fromString(condutorId),
				usuario,
				nome,
				email,
				papeis
		));
	}

	// =========================================================================
	// Contexto e Pré-condições
	// =========================================================================

	@Dado("que o veículo de placa {string} está ativo no cadastro da frota")
	public void veiculoEstaAtivo(String placa) throws Exception {
		UUID id = garantirVeiculoAtivo(placa);
		veiculoAtualId = id;
		placaAtual = placa;
	}

	@E("que o último hodômetro válido no livro de bordo é {int} km")
	public void ultimoHodometroValidoEh(int km) throws Exception {
		VeiculoEstadoResponse estado = consultarEstadoVeiculo(veiculoAtualId);
		if (estado.ultimoHodometroEfetivo() != km) {
			PessoaBdd maria = pessoa("Maria Silva");
			if (!estado.viagemAberta()) {
				HttpResponse<String> s = postJson(
						"/api/v1/veiculos/" + veiculoAtualId + "/saidas",
						tokenPara(maria),
						UUID.randomUUID().toString(),
						new RegistrarSaidaRequest(maria.condutorId(), null, "Garagem Central", "Vistoria", km, gpsDto())
				);
				assertThat(s.statusCode()).isEqualTo(201);
			}
			HttpResponse<String> c = postJson(
					"/api/v1/veiculos/" + veiculoAtualId + "/chegadas",
					tokenPara(maria),
					UUID.randomUUID().toString(),
					new RegistrarChegadaRequest(km, "Ajuste inicial", gpsDto())
			);
			assertThat(c.statusCode()).isEqualTo(201);
		}
	}

	@E("que a condutora {string} está ativa com habilitação válida até {string}")
	public void condutoraAtivaComCnhValida(String nome, String dataValidade) throws Exception {
		PessoaBdd p = pessoa(nome);
		atualizarCondutor(p.condutorId(), LocalDate.parse(dataValidade), true);
	}

	@Dado("que o veículo {string} não possui viagem em andamento")
	public void veiculoNaoPossuiViagemEmAndamento(String placa) throws Exception {
		UUID id = garantirVeiculoAtivo(placa);
		veiculoAtualId = id;
		placaAtual = placa;
		VeiculoEstadoResponse estado = consultarEstadoVeiculo(id);
		assertThat(estado.viagemAberta()).isFalse();
	}

	@E("que o servidor autenticado {string} atua como autor do lançamento")
	public void servidorAtuaComoAutor(String nome) {
		assertThat(pessoa(nome)).isNotNull();
	}

	@Dado("que o veículo {string} possui uma viagem em andamento iniciada com hodômetro {int} km")
	public void veiculoPossuiViagemEmAndamento(String placa, int km) throws Exception {
		iniciarViagem(placa, "Maria Silva", km);
	}

	@Dado("que o veículo {string} possui uma viagem em andamento iniciada por {string} com hodômetro {int} km")
	public void veiculoPossuiViagemEmAndamentoIniciadaPor(String placa, String nomeCondutor, int km) throws Exception {
		iniciarViagem(placa, nomeCondutor, km);
	}

	@Dado("que o condutor {string} está ativo no cadastro com habilitação vencida em {string}")
	public void condutorAtivoComCnhVencida(String nome, String dataVencimento) throws Exception {
		PessoaBdd p = pessoa(nome);
		atualizarCondutor(p.condutorId(), LocalDate.parse(dataVencimento), true);
	}

	@E("que a data atual do servidor é {string}")
	public void dataAtualDoServidorEh(String data) {
		mutableClock.setInstant(Instant.parse(data + "T12:00:00Z"));
	}

	@Dado("que o condutor {string} iniciou uma viagem válida no veículo {string} em {string} com hodômetro {int} km")
	public void condutorIniciouViagemValidaEmData(String nome, String placa, String dataSaida, int km) throws Exception {
		PessoaBdd p = pessoa(nome);
		LocalDate dtSaida = LocalDate.parse(dataSaida);
		atualizarCondutor(p.condutorId(), dtSaida.plusDays(1), true);
		mutableClock.setInstant(Instant.parse(dataSaida + "T12:00:00Z"));
		iniciarViagem(placa, nome, km);
	}

	@E("que sua habilitação venceu em {string} e a data atual do servidor é {string}")
	public void habilitacaoVenceuEDataAtualEh(String dataVencimento, String dataAtual) throws Exception {
		assertThat(ultimoCondutorViagemId).isNotNull();
		atualizarCondutor(ultimoCondutorViagemId, LocalDate.parse(dataVencimento), true);
		mutableClock.setInstant(Instant.parse(dataAtual + "T12:00:00Z"));
	}

	@E("que o último evento válido {string} registrado por {string} informou hodômetro {int} km")
	public void ultimoEventoValidoRegistradoPor(String aliasEvento, String nome, int km) throws Exception {
		PessoaBdd p = pessoa(nome);
		HttpResponse<String> saidaRes = postJson(
				"/api/v1/veiculos/" + veiculoAtualId + "/saidas",
				tokenPara(p),
				UUID.randomUUID().toString(),
				new RegistrarSaidaRequest(p.condutorId(), null, "Garagem Central", "Sede", km, gpsDto())
		);
		assertThat(saidaRes.statusCode()).isEqualTo(201);

		HttpResponse<String> chegadaRes = postJson(
				"/api/v1/veiculos/" + veiculoAtualId + "/chegadas",
				tokenPara(p),
				UUID.randomUUID().toString(),
				new RegistrarChegadaRequest(km, "Registro base " + aliasEvento, gpsDto())
		);
		assertThat(chegadaRes.statusCode()).isEqualTo(201);
		ChegadaRegistradaResponse chegada = jsonMapper.readValue(chegadaRes.body(), ChegadaRegistradaResponse.class);
		eventosPorAlias.put(aliasEvento, chegada.eventoId());
	}

	@Dado("que a condutora {string} está ativa e autenticada")
	public void condutoraAtivaEAutenticada(String nome) throws Exception {
		PessoaBdd p = pessoa(nome);
		atualizarCondutor(p.condutorId(), LocalDate.of(2028, 10, 15), true);
	}

	@Dado("que o servidor autenticado {string} possui apenas o perfil {string}")
	public void servidorPossuiApenasPerfil(String nome, String perfil) {
		PessoaBdd p = pessoa(nome);
		assertThat(p.papeis()).containsExactly(perfil);
	}

	@Dado("que existe uma divergência aberta vinculada ao evento {string}")
	public void existeDivergenciaAbertaVinculadaAoEvento(String aliasEvento) throws Exception {
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		assertThat(eventoId).isNotNull();
		PessoaBdd maria = pessoa("Maria Silva");
		HttpResponse<String> res = postJson(
				"/api/v1/veiculos/" + veiculoAtualId + "/saidas",
				tokenPara(maria),
				UUID.randomUUID().toString(),
				new RegistrarSaidaRequest(maria.condutorId(), null, "Garagem Central", "Unidade Sul", 15120, gpsDto())
		);
		assertThat(res.statusCode()).isEqualTo(201);
		SaidaRegistradaResponse body = jsonMapper.readValue(res.body(), SaidaRegistradaResponse.class);
		assertThat(body.divergenciaHodometroDetectada()).isTrue();
	}

	@E("que a usuária {string} está autenticada com o perfil {string}")
	public void usuariaAutenticadaComPerfil(String nome, String perfil) {
		PessoaBdd p = pessoa(nome);
		assertThat(p.papeis()).contains(perfil);
	}

	@Dado("que o evento {string} já possui um {string} anterior com hodômetro {int} km")
	public void eventoJaPossuiRetificacaoAnterior(String aliasEvento, String tipoEvento, int novoHodometro) throws Exception {
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		assertThat(eventoId).isNotNull();
		PessoaBdd ana = pessoa("Ana Gestora");
		HttpResponse<String> res = postJson(
				"/api/v1/gestao/eventos/" + eventoId + "/retificacoes",
				tokenPara(ana),
				UUID.randomUUID().toString(),
				new RegistrarRetificacaoRequest("Retificação inicial de conferência", novoHodometro)
		);
		assertThat(res.statusCode()).isEqualTo(201);
		EventoLedgerResumo resumo = jsonMapper.readValue(res.body(), EventoLedgerResumo.class);
		retificacoesEmitidas.add(resumo.eventoId());
	}

	@E("que o servidor autenticado {string} possui o perfil {string}")
	public void servidorAutenticadoPossuiPerfil(String nome, String perfil) {
		PessoaBdd p = pessoa(nome);
		assertThat(p.papeis()).contains(perfil);
	}

	@Dado("que {string} já enviou uma saída com chave de idempotência {string} e hodômetro {int} km gravada com sucesso")
	public void jaEnviouSaidaComIdempotencyKey(String nome, String idemKey, int km) throws Exception {
		PessoaBdd p = pessoa(nome);
		RegistrarSaidaRequest req = new RegistrarSaidaRequest(
				p.condutorId(),
				null,
				"Garagem Central",
				"Sede Administrativa",
				km,
				gpsDto()
		);
		lastSaidaJson = jsonMapper.writeValueAsString(req);
		lastIdempotencyKey = idemKey;
		lastResponse = postRawJson("/api/v1/veiculos/" + veiculoAtualId + "/saidas", tokenPara(p), idemKey, lastSaidaJson);
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		SaidaRegistradaResponse res = jsonMapper.readValue(lastResponse.body(), SaidaRegistradaResponse.class);
		lastEventoCriadoId = res.eventoId();
	}

	@Dado("que o navegador do celular negou acesso à geolocalização")
	public void navegadorNegouAcessoGeolocalizacao() {
		gpsStatus = "NEGADA";
	}

	@Dado("que o veículo de placa {string} foi inativado pelo Setor de Gestão da Frota")
	public void veiculoFoiInativadoPelaGestao(String placa) throws Exception {
		UUID id = garantirVeiculoAtivo(placa);
		PessoaBdd ana = pessoa("Ana Gestora");
		HttpResponse<String> patchRes = patchJson(
				"/api/v1/gestao/veiculos/" + id,
				tokenPara(ana),
				new AtualizarVeiculoRequest(null, null, "INATIVO")
		);
		assertThat(patchRes.statusCode()).isEqualTo(200);
		veiculoAtualId = id;
		placaAtual = placa;
	}

	// =========================================================================
	// Ações (Quando)
	// =========================================================================

	@Quando("{string} registra uma saída para a condutora {string} com origem {string}, destino {string}, modo {string} e hodômetro {int} km")
	public void registraSaidaParaCondutora(String autorNome, String condutoraNome, String origem, String destino, String modo, int km) throws Exception {
		executarSaida(autorNome, condutoraNome, origem, destino, modo, null, km);
	}

	@Quando("a condutora {string} registra uma chegada com hodômetro {int} km")
	public void condutoraRegistraChegada(String nome, int km) throws Exception {
		executarChegada(nome, veiculoAtualId, km);
	}

	@Quando("a condutora {string} tenta registrar uma chegada com hodômetro {int} km")
	public void condutoraTentaRegistrarChegada(String nome, int km) throws Exception {
		executarChegada(nome, veiculoAtualId, km);
	}

	@Quando("a condutora {string} registra uma nova saída com origem {string}, destino {string}, modo {string}, referência {string} e hodômetro {int} km")
	public void condutoraRegistraNovaSaidaComReferencia(String nome, String origem, String destino, String modo, String referencia, int km) throws Exception {
		executarSaida(nome, nome, origem, destino, modo, referencia, km);
	}

	@Quando("{string} tenta registrar uma saída com origem {string}, destino {string}, modo {string} e hodômetro {int} km")
	public void tentaRegistrarSaida(String nome, String origem, String destino, String modo, int km) throws Exception {
		executarSaida(nome, nome, origem, destino, modo, null, km);
	}

	@Quando("{string} registra a chegada com hodômetro {int} km")
	public void registraChegada(String nome, int km) throws Exception {
		executarChegada(nome, veiculoAtualId, km);
	}

	@Quando("{string} registra uma saída no veículo {string} com hodômetro {int} km")
	public void registraSaidaNoVeiculoComHodometro(String nome, String placa, int km) throws Exception {
		UUID id = veiculosPorPlaca.get(placa);
		assertThat(id).isNotNull();
		veiculoAtualId = id;
		placaAtual = placa;
		executarSaida(nome, nome, "Garagem Central", "Unidade Operacional", "USO_SETORIAL", null, km);
	}

	@Quando("{string} tenta emitir uma retificação para o evento {string} alterando o hodômetro para {int} km")
	public void tentaEmitirRetificacao(String nome, String aliasEvento, int novoHodometro) throws Exception {
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		assertThat(eventoId).isNotNull();
		PessoaBdd p = pessoa(nome);
		lastResponse = postJson(
				"/api/v1/gestao/eventos/" + eventoId + "/retificacoes",
				tokenPara(p),
				UUID.randomUUID().toString(),
				new RegistrarRetificacaoRequest("Tentativa de retificação pelo servidor", novoHodometro)
		);
	}

	@Quando("{string} emite um {string} referenciando {string} com hodômetro {int} km e justificativa {string}")
	public void emiteEventoRetificado(String nome, String tipoEvento, String aliasEvento, int novoHodometro, String justificativa) throws Exception {
		emitirRetificacao(nome, aliasEvento, novoHodometro, justificativa);
	}

	@Quando("{string} emite um novo {string} referenciando {string} com hodômetro {int} km e justificativa {string}")
	public void emiteNovoEventoRetificado(String nome, String tipoEvento, String aliasEvento, int novoHodometro, String justificativa) throws Exception {
		emitirRetificacao(nome, aliasEvento, novoHodometro, justificativa);
	}

	@Quando("{string} confirma um abastecimento com hodômetro {int} km, {word} litros, preço por litro {word} e valor total {word}")
	public void confirmaAbastecimento(String nome, int km, String litrosStr, String precoPorLitroStr, String valorTotalStr) throws Exception {
		BigDecimal litros = new BigDecimal(litrosStr);
		BigDecimal precoPorLitro = new BigDecimal(precoPorLitroStr);
		BigDecimal valorTotal = new BigDecimal(valorTotalStr);
		PessoaBdd p = pessoa(nome);
		lastResponse = postJson(
				"/api/v1/veiculos/" + veiculoAtualId + "/abastecimentos",
				tokenPara(p),
				UUID.randomUUID().toString(),
				new RegistrarAbastecimentoRequest(km, litros, precoPorLitro, valorTotal, "Posto Central", gpsDto())
		);
		if (lastResponse.statusCode() == 201) {
			AbastecimentoRegistradoResponse body = jsonMapper.readValue(lastResponse.body(), AbastecimentoRegistradoResponse.class);
			lastEventoCriadoId = body.eventoId();
		}
	}

	@Quando("{string} registra um pedágio no valor de {word} na praça {string}")
	public void registraPedagio(String nome, String valorPagoStr, String praca) throws Exception {
		BigDecimal valorPago = new BigDecimal(valorPagoStr);
		PessoaBdd p = pessoa(nome);
		lastResponse = postJson(
				"/api/v1/veiculos/" + veiculoAtualId + "/pedagios",
				tokenPara(p),
				UUID.randomUUID().toString(),
				new RegistrarPedagioRequest(valorPago, praca, gpsDto())
		);
		if (lastResponse.statusCode() == 201) {
			EventoLedgerResumo body = jsonMapper.readValue(lastResponse.body(), EventoLedgerResumo.class);
			lastEventoCriadoId = body.eventoId();
		}
	}

	@Quando("o aplicativo reenvia exatamente a mesma saída com a mesma chave {string} e hodômetro {int} km")
	public void aplicativoReenviaMesmaSaida(String idemKey, int km) throws Exception {
		PessoaBdd maria = pessoa("Maria Silva");
		lastResponse = postRawJson("/api/v1/veiculos/" + veiculoAtualId + "/saidas", tokenPara(maria), idemKey, lastSaidaJson);
	}

	@Quando("chega uma requisição com a mesma chave {string} mas com hodômetro {int} km")
	public void chegaRequisicaoComMesmaChaveEHodometroDiferente(String idemKey, int km) throws Exception {
		PessoaBdd maria = pessoa("Maria Silva");
		RegistrarSaidaRequest req = new RegistrarSaidaRequest(
				maria.condutorId(),
				null,
				"Garagem Central",
				"Sede Administrativa",
				km,
				gpsDto()
		);
		lastResponse = postJson("/api/v1/veiculos/" + veiculoAtualId + "/saidas", tokenPara(maria), idemKey, req);
	}

	@Quando("{string} registra uma chegada no veículo {string} com hodômetro {int} km")
	public void registraChegadaNoVeiculo(String nome, String placa, int km) throws Exception {
		UUID id = veiculosPorPlaca.get(placa);
		assertThat(id).isNotNull();
		veiculoAtualId = id;
		placaAtual = placa;

		VeiculoEstadoResponse estado = consultarEstadoVeiculo(id);
		if (!estado.viagemAberta()) {
			PessoaBdd p = pessoa(nome);
			HttpResponse<String> saida = postJson(
					"/api/v1/veiculos/" + id + "/saidas",
					tokenPara(p),
					UUID.randomUUID().toString(),
					new RegistrarSaidaRequest(p.condutorId(), null, "Garagem Central", "Unidade Leste", Math.max(0, km - 50), new TelemetriaGpsDto("INDISPONIVEL", null, null, null))
			);
			assertThat(saida.statusCode()).isEqualTo(201);
		}

		expectedServerInstant = Instant.parse("2026-12-23T15:30:45Z");
		mutableClock.setInstant(expectedServerInstant);
		executarChegada(nome, id, km);
	}

	@Quando("{string} escaneia o QR Code do veículo {string} e tenta registrar uma saída")
	public void escaneiaQrCodeETentaRegistrarSaida(String nome, String placa) throws Exception {
		UUID id = veiculosPorPlaca.get(placa);
		assertThat(id).isNotNull();
		veiculoAtualId = id;
		placaAtual = placa;

		PessoaBdd p = pessoa(nome);
		HttpResponse<String> qrRes = get("/api/v1/veiculos/" + id, tokenPara(p));
		assertThat(qrRes.statusCode()).isEqualTo(200);
		VeiculoEstadoResponse estado = jsonMapper.readValue(qrRes.body(), VeiculoEstadoResponse.class);
		assertThat(estado.status()).isEqualTo("INATIVO");
		assertThat(estado.links()).containsOnlyKeys("self");

		executarSaida(nome, nome, "Garagem Central", "Unidade Leste", "USO_SETORIAL", null, 100);
	}

	// =========================================================================
	// Verificações (Então / E)
	// =========================================================================

	@Então("o livro de bordo grava um evento imutável de {string} com hodômetro {int} km")
	public void livroGravaEventoImutavelComHodometro(String tipoEventoDominio, int km) {
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		String tipoDb = mapTipoDominioParaDb(tipoEventoDominio);
		LedgerEventoEntity evento = ledgerRepository.findById(lastEventoCriadoId).orElseThrow();
		assertThat(evento.getTipoEvento()).isEqualTo(tipoDb);
		assertThat(evento.getHodometro()).isEqualTo(km);
	}

	@E("o evento registra {string} como autor do lançamento e {string} como condutora habilitada")
	public void eventoRegistraAutorECondutora(String autorNome, String condutoraNome) {
		PessoaBdd autor = pessoa(autorNome);
		PessoaBdd condutora = pessoa(condutoraNome);
		LedgerEventoEntity evento = ledgerRepository.findById(lastEventoCriadoId).orElseThrow();
		assertThat(evento.getAutorLancamentoId()).isEqualTo(autor.autorId());
		assertThat(evento.getCondutorHabilitadoId()).isEqualTo(condutora.condutorId());
	}

	@E("o veículo passa a ter uma viagem em andamento")
	public void veiculoPassaATerViagemEmAndamento() throws Exception {
		VeiculoEstadoResponse estado = consultarEstadoVeiculo(veiculoAtualId);
		assertThat(estado.viagemAberta()).isTrue();
		assertThat(estado.links()).containsKey("registrar-chegada");
	}

	@E("a viagem em andamento é encerrada")
	public void viagemEmAndamentoEhEncerrada() throws Exception {
		VeiculoEstadoResponse estado = consultarEstadoVeiculo(veiculoAtualId);
		assertThat(estado.viagemAberta()).isFalse();
		assertThat(estado.links()).doesNotContainKey("registrar-chegada");
	}

	@Então("o sistema rejeita o lançamento informando que não há viagem aberta para o veículo")
	public void rejeitaPorFaltaDeViagemAberta() {
		assertThat(lastResponse.statusCode()).isEqualTo(422);
		assertThat(lastResponse.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
		ProblemDetailResponse problem = jsonMapper.readValue(lastResponse.body(), ProblemDetailResponse.class);
		assertThat(problem.errorCode().name()).isEqualTo("CHEGADA_SEM_VIAGEM_ABERTA");
		assertThat(problem.detail()).containsIgnoringCase("viagem em aberto");
	}

	@E("a mensagem não exibe dados de condutores ou lançamentos anteriores")
	public void mensagemNaoExibeDadosDeCondutoresOuLancamentosAnteriores() {
		String body = lastResponse.body();
		for (String nome : pessoasPorNome.keySet()) {
			assertThat(body).doesNotContain(nome);
		}
		assertThat(body).doesNotContain("42100");
		assertThat(body).doesNotContain("EVT-");
	}

	@E("orienta acionar o Setor de Gestão da Frota para eventual registro retroativo")
	public void orientaAcionarSetorGestaoParaRegistroRetroativo() {
		ProblemDetailResponse problem = jsonMapper.readValue(lastResponse.body(), ProblemDetailResponse.class);
		assertThat(problem.detail()).contains("Setor de Gestão da Frota");
		assertThat(problem.detail()).containsIgnoringCase("retroativo");
	}

	@Então("o livro de bordo grava primeiro uma {string} com origem {string} e hodômetro {int} km")
	public void livroGravaPrimeiroChegadaAutomatica(String tipoDominio, String origemChegada, int km) {
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		SaidaRegistradaResponse res = jsonMapper.readValue(lastResponse.body(), SaidaRegistradaResponse.class);
		assertThat(res.autoFechamentoAplicado()).isTrue();

		List<LedgerEventoEntity> eventos = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoAtualId);
		LedgerEventoEntity novaSaida = eventos.stream()
				.filter(e -> e.getId().equals(res.eventoId()))
				.findFirst()
				.orElseThrow();
		LedgerEventoEntity autoChegada = eventos.stream()
				.filter(e -> "CHEGADA".equals(e.getTipoEvento()) && origemChegada.equals(e.getOrigemChegada()))
				.reduce((_, second) -> second)
				.orElseThrow();

		assertThat(autoChegada.getHodometro()).isEqualTo(km);
		assertThat(autoChegada.getSeq()).isLessThan(novaSaida.getSeq());
		assertThat(autoChegada.getRegistradoEm()).isEqualTo(novaSaida.getRegistradoEm());
	}

	@E("grava em seguida a nova {string} para {string} com hodômetro {int} km na mesma operação atômica")
	public void gravaEmSeguidaNovaSaidaNaMesmaOperacaoAtomica(String tipoDominio, String nomeCondutora, int km) {
		SaidaRegistradaResponse res = jsonMapper.readValue(lastResponse.body(), SaidaRegistradaResponse.class);
		PessoaBdd condutora = pessoa(nomeCondutora);
		LedgerEventoEntity novaSaida = ledgerRepository.findById(res.eventoId()).orElseThrow();
		assertThat(novaSaida.getTipoEvento()).isEqualTo(mapTipoDominioParaDb(tipoDominio));
		assertThat(novaSaida.getCondutorHabilitadoId()).isEqualTo(condutora.condutorId());
		assertThat(novaSaida.getHodometro()).isEqualTo(km);
	}

	@E("uma notificação educativa assíncrona é enfileirada para {string}")
	public void notificacaoEducativaAssincronaEnfileiradaPara(String nome) throws Exception {
		PessoaBdd destinatario = pessoa(nome);
		List<AlertaAuditoriaEntity> alertas = alertaRepository.findAll().stream()
				.filter(a -> a.getVeiculoId().equals(veiculoAtualId))
				.filter(a -> destinatario.email().equals(a.getDestinatarioEmail()))
				.toList();
		assertThat(alertas).isNotEmpty();
		aguardarEmailNoMailpit(destinatario.email(), placaAtual);
	}

	@E("{string} não recebe alertas nem detalhes sobre o esquecimento de {string}")
	public void condutoraNaoRecebeAlertasSobreEsquecimento(String nomeAtual, String nomeAnterior) {
		PessoaBdd atual = pessoa(nomeAtual);
		PessoaBdd anterior = pessoa(nomeAnterior);
		String body = lastResponse.body();
		assertThat(body).doesNotContain(anterior.nome());
		assertThat(body).doesNotContain(anterior.email());
		assertThat(body).doesNotContainIgnoringCase("esquecimento");

		List<AlertaAuditoriaEntity> alertasParaAtual = alertaRepository.findAll().stream()
				.filter(a -> atual.email().equals(a.getDestinatarioEmail()))
				.toList();
		assertThat(alertasParaAtual).isEmpty();
	}

	@Então("o sistema bloqueia a saída informando que a CNH consta como expirada no cadastro")
	public void bloqueiaSaidaCnhExpirada() {
		assertThat(lastResponse.statusCode()).isEqualTo(422);
		assertThat(lastResponse.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
		ProblemDetailResponse problem = jsonMapper.readValue(lastResponse.body(), ProblemDetailResponse.class);
		assertThat(problem.errorCode().name()).isEqualTo("CNH_EXPIRADA");
		assertThat(problem.detail()).containsIgnoringCase("expirada");
	}

	@E("o cadastro do condutor {string} é desabilitado automaticamente até a adequação do documento junto ao Setor de Gestão da Frota")
	public void cadastroCondutorDesabilitadoAutomaticamente(String nome) {
		PessoaBdd p = pessoa(nome);
		CondutorEntity entity = condutorRepository.findById(p.condutorId()).orElseThrow();
		assertThat(entity.isHabilitado()).isFalse();
		ProblemDetailResponse problem = jsonMapper.readValue(lastResponse.body(), ProblemDetailResponse.class);
		assertThat(problem.detail()).contains("Setor de Gestão da Frota");
	}

	@E("nenhum evento de {string} é gravado no livro de bordo")
	public void nenhumEventoGravadoNoLivro(String tipoDominio) {
		String tipoDb = mapTipoDominioParaDb(tipoDominio);
		long count = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoAtualId).stream()
				.filter(e -> tipoDb.equals(e.getTipoEvento()))
				.count();
		assertThat(count).isZero();
	}

	@Então("o livro de bordo grava normalmente a {string} para encerrar a viagem em trânsito")
	public void gravaNormalmenteChegadaParaEncerrarViagem(String tipoDominio) throws Exception {
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		ChegadaRegistradaResponse res = jsonMapper.readValue(lastResponse.body(), ChegadaRegistradaResponse.class);
		assertThat(res.alertaCnhVencidaEmTransito()).isTrue();
		LedgerEventoEntity evento = ledgerRepository.findById(res.eventoId()).orElseThrow();
		assertThat(evento.getTipoEvento()).isEqualTo(mapTipoDominioParaDb(tipoDominio));
		assertThat(consultarEstadoVeiculo(veiculoAtualId).viagemAberta()).isFalse();
	}

	@E("o sistema emite alerta de auditoria para o Setor de Gestão da Frota e desabilita {string} para novas saídas até a regularização")
	public void emiteAlertaAuditoriaEDesabilitaCondutor(String nome) throws Exception {
		PessoaBdd p = pessoa(nome);
		CondutorEntity entity = condutorRepository.findById(p.condutorId()).orElseThrow();
		assertThat(entity.isHabilitado()).isFalse();

		List<AlertaAuditoriaEntity> alertas = alertaRepository.findAll().stream()
				.filter(a -> a.getVeiculoId().equals(veiculoAtualId))
				.filter(a -> "CNH_VENCIDA_EM_TRANSITO".equals(a.getTipoAlerta()))
				.filter(a -> DestinatarioAlertaPort.GESTAO_FROTA_EMAIL.equals(a.getDestinatarioEmail()))
				.toList();
		assertThat(alertas).isNotEmpty();
		aguardarEmailNoMailpit(DestinatarioAlertaPort.GESTAO_FROTA_EMAIL, placaAtual);
	}

	@Então("o livro de bordo grava normalmente a {string} com hodômetro {int} km")
	public void gravaNormalmenteEventoComHodometro(String tipoDominio, int km) {
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		LedgerEventoEntity evento = ledgerRepository.findById(lastEventoCriadoId).orElseThrow();
		assertThat(evento.getTipoEvento()).isEqualTo(mapTipoDominioParaDb(tipoDominio));
		assertThat(evento.getHodometro()).isEqualTo(km);
	}

	@E("a tela de {string} não exibe o hodômetro anterior nem qualquer alerta de divergência")
	public void telaNaoExibeHodometroAnteriorNemAlerta(String nome) {
		String body = lastResponse.body();
		assertThat(body).doesNotContain("150000");
		assertThat(body).doesNotContain("João Pereira");
		assertThat(body).doesNotContain("detalheAuditoria");
		assertThat(body).doesNotContain("Hodômetro informado");
	}

	@E("o sistema emite o evento de domínio {string} vinculando o novo evento ao {string}")
	public void emiteEventoDivergenciaVinculandoAoAnterior(String tipoDominio, String aliasAnterior) {
		UUID eventoAnteriorId = eventosPorAlias.get(aliasAnterior);
		assertThat(eventoAnteriorId).isNotNull();
		String tipoDb = mapTipoDominioParaDb(tipoDominio);

		List<LedgerEventoEntity> divergencias = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoAtualId).stream()
				.filter(e -> tipoDb.equals(e.getTipoEvento()))
				.filter(e -> eventoAnteriorId.equals(e.getEventoReferenciadoId()))
				.filter(e -> lastEventoCriadoId.equals(e.getEventoSecundarioId()))
				.toList();
		assertThat(divergencias).isNotEmpty();
	}

	@E("uma notificação educativa assíncrona é enfileirada para {string} com ciência para o Setor de Gestão da Frota")
	public void notificacaoEducativaComCienciaGestao(String nome) throws Exception {
		PessoaBdd destinatario = pessoa(nome);
		List<AlertaAuditoriaEntity> alertas = alertaRepository.findAll().stream()
				.filter(a -> a.getVeiculoId().equals(veiculoAtualId))
				.filter(a -> "DIVERGENCIA_HODOMETRO".equals(a.getTipoAlerta()))
				.filter(a -> destinatario.email().equals(a.getDestinatarioEmail()))
				.toList();
		assertThat(alertas).isNotEmpty();

		PessoaBdd ana = pessoa("Ana Gestora");
		HttpResponse<String> audRes = get(
				"/api/v1/gestao/auditoria/eventos?veiculoId=" + veiculoAtualId + "&apenasDivergenciasPendentes=true",
				tokenPara(ana)
		);
		assertThat(audRes.statusCode()).isEqualTo(200);
		AuditoriaEventoPage page = jsonMapper.readValue(audRes.body(), AuditoriaEventoPage.class);
		assertThat(page.content()).isNotEmpty();

		aguardarEmailNoMailpit(destinatario.email(), placaAtual);
	}

	@Então("o sistema rejeita a operação por falta de permissão")
	public void rejeitaPorFaltaDePermissao() {
		assertThat(lastResponse.statusCode()).isEqualTo(403);
		assertThat(lastResponse.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
		ProblemDetailResponse problem = jsonMapper.readValue(lastResponse.body(), ProblemDetailResponse.class);
		assertThat(problem.errorCode().name()).isEqualTo("RETIFICACAO_NAO_AUTORIZADA");
	}

	@E("o evento {string} permanece inalterado no livro de bordo")
	public void eventoPermaneceInalterado(String aliasEvento) {
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		LedgerEventoEntity evento = ledgerRepository.findById(eventoId).orElseThrow();
		assertThat(evento.getHodometro()).isEqualTo(150000);
		long retificacoes = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoAtualId).stream()
				.filter(e -> "RETIFICACAO".equals(e.getTipoEvento()))
				.count();
		assertThat(retificacoes).isZero();
	}

	@Então("o evento original {string} permanece intacto no histórico")
	public void eventoOriginalPermaneceIntacto(String aliasEvento) {
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		LedgerEventoEntity evento = ledgerRepository.findById(eventoId).orElseThrow();
		assertThat(evento.getHodometro()).isEqualTo(150000);
	}

	@E("o {string} é gravado no livro de bordo vinculado a {string}")
	public void retificacaoGravadaVinculadaAoEvento(String tipoDominio, String aliasEvento) {
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		LedgerEventoEntity retificacao = ledgerRepository.findById(lastRetificacaoId).orElseThrow();
		assertThat(retificacao.getTipoEvento()).isEqualTo(mapTipoDominioParaDb(tipoDominio));
		assertThat(retificacao.getEventoReferenciadoId()).isEqualTo(eventoId);
	}

	@E("a divergência vinculada a {string} passa ao estado resolvida")
	public void divergenciaPassaAoEstadoResolvida(String aliasEvento) throws Exception {
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		List<AlertaAuditoriaEntity> alertas = alertaRepository.findAll().stream()
				.filter(a -> eventoId.equals(a.getEventoOrigemId()) || eventoId.equals(a.getEventoAlvoId()))
				.toList();
		assertThat(alertas).isNotEmpty();
		assertThat(alertas).allSatisfy(a -> {
			assertThat(a.isResolvido()).isTrue();
			assertThat(a.getResolvidoPorEventoId()).isEqualTo(lastRetificacaoId);
			assertThat(a.getResolvidoEm()).isNotNull();
		});

		PessoaBdd ana = pessoa("Ana Gestora");
		HttpResponse<String> audRes = get(
				"/api/v1/gestao/auditoria/eventos?veiculoId=" + veiculoAtualId + "&apenasDivergenciasPendentes=true",
				tokenPara(ana)
		);
		assertThat(audRes.statusCode()).isEqualTo(200);
		AuditoriaEventoPage page = jsonMapper.readValue(audRes.body(), AuditoriaEventoPage.class);
		assertThat(page.meta().totalElements()).isZero();
	}

	@E("o hodômetro efetivo vigente do veículo passa a considerar o valor retificado nos cálculos futuros")
	public void hodometroEfetivoVigenteConsideraValorRetificado() throws Exception {
		VeiculoEstadoResponse estado = consultarEstadoVeiculo(veiculoAtualId);
		assertThat(estado.ultimoHodometroEfetivo()).isEqualTo(15000);
	}

	@Então("o livro de bordo mantém o evento original {string} e ambas as retificações na linha do tempo")
	public void livroMantemEventoOriginalEAmbasRetificacoes(String aliasEvento) {
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		List<LedgerEventoEntity> eventos = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoAtualId);
		assertThat(eventos).anyMatch(e -> eventoId.equals(e.getId()) && Integer.valueOf(150000).equals(e.getHodometro()));
		List<LedgerEventoEntity> retificacoes = eventos.stream()
				.filter(e -> "RETIFICACAO".equals(e.getTipoEvento()) && eventoId.equals(e.getEventoReferenciadoId()))
				.toList();
		assertThat(retificacoes).hasSize(2);
		assertThat(retificacoes).extracting(LedgerEventoEntity::getHodometro).containsExactly(15000, 15080);
	}

	@E("o hodômetro efetivo do evento {string} passa a ser {int} km")
	public void hodometroEfetivoPassaASer(String aliasEvento, int kmEsperado) throws Exception {
		VeiculoEstadoResponse estado = consultarEstadoVeiculo(veiculoAtualId);
		assertThat(estado.ultimoHodometroEfetivo()).isEqualTo(kmEsperado);
	}

	@Então("o sistema deve produzir o resultado {string}")
	public void sistemaProduzResultadoAbastecimento(String resultadoEsperado) throws Exception {
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		AbastecimentoRegistradoResponse res = jsonMapper.readValue(lastResponse.body(), AbastecimentoRegistradoResponse.class);
		LedgerEventoEntity evento = ledgerRepository.findById(res.eventoId()).orElseThrow();
		assertThat(evento.getTipoEvento()).isEqualTo("ABASTECIMENTO");

		switch (resultadoEsperado) {
			case "AbastecimentoRegistrado aceito sem alerta",
				 "AbastecimentoRegistrado aceito dentro da tolerância" -> {
				assertThat(res.divergenciaAritmeticaDetectada()).isFalse();
				List<AlertaAuditoriaEntity> alertas = alertaRepository.findAll().stream()
						.filter(a -> res.eventoId().equals(a.getEventoOrigemId()))
						.toList();
				assertThat(alertas).isEmpty();
			}
			case "AbastecimentoRegistrado aceito com notificação de auditoria para gestão" -> {
				assertThat(res.divergenciaAritmeticaDetectada()).isTrue();
				List<AlertaAuditoriaEntity> alertas = alertaRepository.findAll().stream()
						.filter(a -> res.eventoId().equals(a.getEventoOrigemId()))
						.filter(a -> "DISCREPANCIA_ARITMETICA_ABASTECIMENTO".equals(a.getTipoAlerta()))
						.filter(a -> DestinatarioAlertaPort.GESTAO_FROTA_EMAIL.equals(a.getDestinatarioEmail()))
						.toList();
				assertThat(alertas).isNotEmpty();
				aguardarEmailNoMailpit(DestinatarioAlertaPort.GESTAO_FROTA_EMAIL, placaAtual);
			}
			default -> throw new IllegalArgumentException("Resultado inesperado: " + resultadoEsperado);
		}
	}

	@Então("o livro de bordo grava um evento imutável de {string} com valor {word} e praça {string}")
	public void livroGravaEventoPedagio(String tipoDominio, String valorEsperadoStr, String pracaEsperada) {
		BigDecimal valorEsperado = new BigDecimal(valorEsperadoStr);
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		EventoLedgerResumo res = jsonMapper.readValue(lastResponse.body(), EventoLedgerResumo.class);
		assertThat(res.hodometro()).isNull();

		LedgerEventoEntity evento = ledgerRepository.findById(res.eventoId()).orElseThrow();
		assertThat(evento.getTipoEvento()).isEqualTo(mapTipoDominioParaDb(tipoDominio));
		assertThat(evento.getValorCentavos()).isEqualTo(valorEsperado.movePointRight(2).longValueExact());
		assertThat(evento.getPostoOuPraca()).isEqualTo(pracaEsperada);
	}

	@Então("o sistema retorna o resultado do evento original sem criar um segundo registro no livro de bordo")
	public void sistemaRetornaResultadoOriginalSemDuplicar() {
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		SaidaRegistradaResponse replay = jsonMapper.readValue(lastResponse.body(), SaidaRegistradaResponse.class);
		assertThat(replay.eventoId()).isEqualTo(lastEventoCriadoId);

		long count = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoAtualId).size();
		assertThat(count).isEqualTo(1);
	}

	@Então("o sistema rejeita a requisição com conflito de idempotência")
	public void sistemaRejeitaComConflitoIdempotencia() {
		assertThat(lastResponse.statusCode()).isEqualTo(409);
		assertThat(lastResponse.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
		ProblemDetailResponse problem = jsonMapper.readValue(lastResponse.body(), ProblemDetailResponse.class);
		assertThat(problem.errorCode().name()).isEqualTo("IDEMPOTENCY_CONFLICT");
	}

	@E("o evento original com hodômetro {int} km permanece intacto no livro de bordo")
	public void eventoOriginalComHodometroPermaneceIntacto(int km) {
		List<LedgerEventoEntity> eventos = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoAtualId);
		assertThat(eventos).hasSize(1);
		assertThat(eventos.getFirst().getId()).isEqualTo(lastEventoCriadoId);
		assertThat(eventos.getFirst().getHodometro()).isEqualTo(km);
	}

	@Então("o livro de bordo grava normalmente a {string} com telemetria GPS no status {string}")
	public void livroGravaNormalmenteComGpsStatus(String tipoDominio, String statusGps) {
		assertThat(lastResponse.statusCode()).isEqualTo(201);
		LedgerEventoEntity evento = ledgerRepository.findById(lastEventoCriadoId).orElseThrow();
		assertThat(evento.getTipoEvento()).isEqualTo(mapTipoDominioParaDb(tipoDominio));
		assertThat(evento.getGpsStatus()).isEqualTo(statusGps);
	}

	@E("o carimbo de data e hora é gerado exclusivamente pelo relógio UTC do servidor")
	public void carimboGeradoExclusivamentePeloRelogioUtcServidor() {
		ChegadaRegistradaResponse res = jsonMapper.readValue(lastResponse.body(), ChegadaRegistradaResponse.class);
		assertThat(res.registradoEm()).isEqualTo(expectedServerInstant);
		LedgerEventoEntity evento = ledgerRepository.findById(lastEventoCriadoId).orElseThrow();
		assertThat(evento.getRegistradoEm()).isEqualTo(expectedServerInstant);
	}

	@Então("o sistema bloqueia o lançamento informando que o veículo está fora de operação")
	public void sistemaBloqueiaInformandoVeiculoForaDeOperacao() {
		assertThat(lastResponse.statusCode()).isEqualTo(422);
		assertThat(lastResponse.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
		ProblemDetailResponse problem = jsonMapper.readValue(lastResponse.body(), ProblemDetailResponse.class);
		assertThat(problem.errorCode().name()).isEqualTo("VEICULO_INATIVO");
		assertThat(problem.detail()).containsIgnoringCase("fora de operação");
	}

	// =========================================================================
	// Helpers HTTP, Autenticação e Domínio
	// =========================================================================

	private UUID garantirVeiculoAtivo(String placa) throws Exception {
		UUID existente = veiculosPorPlaca.get(placa);
		if (existente != null) {
			return existente;
		}
		PessoaBdd ana = pessoa("Ana Gestora");
		HttpResponse<String> res = postJson(
				"/api/v1/gestao/veiculos",
				tokenPara(ana),
				null,
				new CriarVeiculoRequest(placa, "Veículo Frota " + placa, "Unidade Operacional")
		);
		assertThat(res.statusCode()).isEqualTo(201);
		VeiculoGestaoResponse criado = jsonMapper.readValue(res.body(), VeiculoGestaoResponse.class);
		veiculosPorPlaca.put(placa, criado.veiculoId());
		return criado.veiculoId();
	}

	private void iniciarViagem(String placa, String nomeCondutor, int km) throws Exception {
		UUID id = garantirVeiculoAtivo(placa);
		veiculoAtualId = id;
		placaAtual = placa;
		PessoaBdd p = pessoa(nomeCondutor);
		HttpResponse<String> res = postJson(
				"/api/v1/veiculos/" + id + "/saidas",
				tokenPara(p),
				UUID.randomUUID().toString(),
				new RegistrarSaidaRequest(p.condutorId(), null, "Garagem Central", "Unidade Leste", km, gpsDto())
		);
		assertThat(res.statusCode()).isEqualTo(201);
		SaidaRegistradaResponse body = jsonMapper.readValue(res.body(), SaidaRegistradaResponse.class);
		lastEventoCriadoId = body.eventoId();
		ultimoCondutorViagemId = p.condutorId();
	}

	private void executarSaida(
			String autorNome,
			String condutoraNome,
			String origem,
			String destino,
			String modo,
			String referencia,
			int km
	) throws Exception {
		PessoaBdd autor = pessoa(autorNome);
		PessoaBdd condutora = pessoa(condutoraNome);
		String ref = "USO_SETORIAL".equals(modo) ? null : referencia;
		RegistrarSaidaRequest req = new RegistrarSaidaRequest(
				condutora.condutorId(),
				ref,
				origem,
				destino,
				km,
				gpsDto()
		);
		lastResponse = postJson(
				"/api/v1/veiculos/" + veiculoAtualId + "/saidas",
				tokenPara(autor),
				UUID.randomUUID().toString(),
				req
		);
		if (lastResponse.statusCode() == 201) {
			SaidaRegistradaResponse res = jsonMapper.readValue(lastResponse.body(), SaidaRegistradaResponse.class);
			lastEventoCriadoId = res.eventoId();
		}
	}

	private void executarChegada(String nome, UUID veiculoId, int km) throws Exception {
		PessoaBdd p = pessoa(nome);
		lastResponse = postJson(
				"/api/v1/veiculos/" + veiculoId + "/chegadas",
				tokenPara(p),
				UUID.randomUUID().toString(),
				new RegistrarChegadaRequest(km, null, gpsDto())
		);
		if (lastResponse.statusCode() == 201) {
			ChegadaRegistradaResponse res = jsonMapper.readValue(lastResponse.body(), ChegadaRegistradaResponse.class);
			lastEventoCriadoId = res.eventoId();
		}
	}

	private void emitirRetificacao(String nome, String aliasEvento, int novoHodometro, String justificativa) throws Exception {
		UUID eventoId = eventosPorAlias.get(aliasEvento);
		assertThat(eventoId).isNotNull();
		PessoaBdd p = pessoa(nome);
		lastResponse = postJson(
				"/api/v1/gestao/eventos/" + eventoId + "/retificacoes",
				tokenPara(p),
				UUID.randomUUID().toString(),
				new RegistrarRetificacaoRequest(justificativa, novoHodometro)
		);
		if (lastResponse.statusCode() == 201) {
			EventoLedgerResumo res = jsonMapper.readValue(lastResponse.body(), EventoLedgerResumo.class);
			lastRetificacaoId = res.eventoId();
			retificacoesEmitidas.add(res.eventoId());
		}
	}

	private void atualizarCondutor(UUID condutorId, LocalDate validadeCnh, boolean habilitado) throws Exception {
		PessoaBdd ana = pessoa("Ana Gestora");
		HttpResponse<String> res = patchJson(
				"/api/v1/gestao/condutores/" + condutorId,
				tokenPara(ana),
				new AtualizarCondutorRequest(validadeCnh, habilitado)
		);
		assertThat(res.statusCode()).isEqualTo(200);
	}

	private VeiculoEstadoResponse consultarEstadoVeiculo(UUID veiculoId) throws Exception {
		HttpResponse<String> res = get("/api/v1/veiculos/" + veiculoId, tokenPara(pessoa("Maria Silva")));
		assertThat(res.statusCode()).isEqualTo(200);
		return jsonMapper.readValue(res.body(), VeiculoEstadoResponse.class);
	}

	private PessoaBdd pessoa(String nome) {
		PessoaBdd p = pessoasPorNome.get(nome);
		if (p == null) {
			throw new IllegalArgumentException("Pessoa não mapeada no BDD: " + nome);
		}
		return p;
	}

	private String tokenPara(PessoaBdd pessoa) {
		return jwtTokenService.generateAccessToken(pessoa.toLdapUser());
	}

	private TelemetriaGpsDto gpsDto() {
		return new TelemetriaGpsDto(gpsStatus, null, null, null);
	}

	private String mapTipoDominioParaDb(String tipoDominio) {
		return switch (tipoDominio) {
			case "SaidaRegistrada" -> "SAIDA";
			case "ChegadaRegistrada" -> "CHEGADA";
			case "AbastecimentoRegistrado" -> "ABASTECIMENTO";
			case "PedagioRegistrado" -> "PEDAGIO";
			case "DivergenciaHodometroDetectada" -> "DIVERGENCIA_HODOMETRO";
			case "EventoRetificado" -> "RETIFICACAO";
			default -> throw new IllegalArgumentException("Tipo de evento desconhecido: " + tipoDominio);
		};
	}

	private HttpResponse<String> get(String path, String bearerToken) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Authorization", "Bearer " + bearerToken)
				.GET()
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> postJson(String path, String bearerToken, String idempotencyKey, Object body) throws Exception {
		String json = jsonMapper.writeValueAsString(body);
		return postRawJson(path, bearerToken, idempotencyKey, json);
	}

	private HttpResponse<String> postRawJson(String path, String bearerToken, String idempotencyKey, String rawJson) throws Exception {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Authorization", "Bearer " + bearerToken)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(rawJson));
		if (idempotencyKey != null) {
			builder.header("Idempotency-Key", idempotencyKey);
		}
		return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> patchJson(String path, String bearerToken, Object body) throws Exception {
		String json = jsonMapper.writeValueAsString(body);
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Authorization", "Bearer " + bearerToken)
				.header("Content-Type", "application/json")
				.method("PATCH", HttpRequest.BodyPublishers.ofString(json))
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private void limparMailpit() throws Exception {
		String url = "http://" + mailpitHost + ":" + mailpitHttpPort + "/api/v1/messages";
		HttpRequest req = HttpRequest.newBuilder(URI.create(url)).DELETE().build();
		httpClient.send(req, HttpResponse.BodyHandlers.ofString());
	}

	private void aguardarEmailNoMailpit(String destinatarioEmail, String placa) throws Exception {
		String url = "http://" + mailpitHost + ":" + mailpitHttpPort + "/api/v1/messages";
		long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
		while (System.nanoTime() < deadline) {
			HttpResponse<String> resp = httpClient.send(
					HttpRequest.newBuilder(URI.create(url)).GET().build(),
					HttpResponse.BodyHandlers.ofString()
			);
			if (resp.statusCode() == 200) {
				JsonNode root = jsonMapper.readTree(resp.body());
				for (JsonNode msg : root.path("messages")) {
					String subject = msg.path("Subject").asString("");
					if (subject.contains(placa)) {
						for (JsonNode to : msg.path("To")) {
							if (destinatarioEmail.equalsIgnoreCase(to.path("Address").asString(""))) {
								return;
							}
						}
					}
				}
			}
			Thread.sleep(150);
		}
		throw new AssertionError("E-mail esperado não foi entregue no Mailpit para " + destinatarioEmail + " (placa " + placa + ")");
	}
}
