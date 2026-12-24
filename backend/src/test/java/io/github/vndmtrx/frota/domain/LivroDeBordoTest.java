package io.github.vndmtrx.frota.domain;

import io.github.vndmtrx.frota.domain.AlertaAuditoria.TipoAlerta;
import io.github.vndmtrx.frota.domain.EventoLedger.ChegadaRegistrada;
import io.github.vndmtrx.frota.domain.EventoLedger.DivergenciaHodometroDetectada;
import io.github.vndmtrx.frota.domain.EventoLedger.EventoRetificado;
import io.github.vndmtrx.frota.domain.EventoLedger.OrigemChegada;
import io.github.vndmtrx.frota.domain.EventoLedger.PedagioRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.SaidaRegistrada;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LivroDeBordoTest {

	private static final Instant AGORA = Instant.parse("2026-12-24T11:30:00Z");
	private static final LocalDate HOJE = LocalDate.of(2026, 12, 24);
	private static final UUID AUTOR_ID = UUID.randomUUID();
	private static final ReferenciaReserva RESERVA = new ReferenciaReserva.UsoSetorial(UUID.randomUUID());
	private static final LeituraGps GPS = new LeituraGps.Capturada(-23.55, -46.63, 10.0);

	private CondutorHabilitado condutorValido() {
		return new CondutorHabilitado(UUID.randomUUID(), "Condutor A", HOJE.plusDays(60), true);
	}

	private LivroDeBordo novoLivroAtivo(int kmInicial) {
		return new LivroDeBordo(UUID.randomUUID(), true, new Hodometro(kmInicial));
	}

	@Test
	void deveRegistrarSaidaSeparandoAutorECondutor() {
		LivroDeBordo livro = novoLivroAtivo(10000);
		CondutorHabilitado condutor = condutorValido();

		ResultadoRegistro resultado = livro.registrarSaida("k1", AUTOR_ID, condutor, new Hodometro(10000), RESERVA, GPS, AGORA);

		SaidaRegistrada saida = (SaidaRegistrada) resultado.eventosGerados().getFirst();
		assertThat(saida.autorLancamentoId()).isEqualTo(AUTOR_ID);
		assertThat(saida.condutorId()).isEqualTo(condutor.id());
		assertThat(resultado.alertasInternosAuditoria()).isEmpty();
		assertThat(resultado.idempotenteReaproveitado()).isFalse();
		assertThat(livro.isViagemEmAndamento()).isTrue();
	}

	@Test
	void deveRegistrarChegadaManualEncerrandoViagem() {
		LivroDeBordo livro = novoLivroAtivo(10000);
		CondutorHabilitado condutor = condutorValido();
		livro.registrarSaida("k1", AUTOR_ID, condutor, new Hodometro(10000), RESERVA, GPS, AGORA);

		ResultadoRegistro chegada = livro.registrarChegada("k2", AUTOR_ID, condutor, new Hodometro(10080), GPS, AGORA.plusSeconds(3600));

		assertThat(((ChegadaRegistrada) chegada.eventosGerados().getFirst()).origem()).isEqualTo(OrigemChegada.MANUAL);
		assertThat(chegada.alertasInternosAuditoria()).isEmpty();
		assertThat(livro.isViagemEmAndamento()).isFalse();
		assertThat(livro.getUltimoHodometroEfetivo()).isEqualTo(new Hodometro(10080));
		assertThat(livro.getEventos()).hasSize(2);
	}

	@Test
	void deveBloquearSaidaComCnhExpirada() {
		LivroDeBordo livro = novoLivroAtivo(10000);
		CondutorHabilitado expirado = new CondutorHabilitado(UUID.randomUUID(), "Expirado", HOJE.minusDays(1), true);

		assertThatThrownBy(() -> livro.registrarSaida("k1", AUTOR_ID, expirado, new Hodometro(10000), RESERVA, GPS, AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.CNH_EXPIRADA);
	}

	@Test
	void deveBloquearSaidaDeCondutorInativoComCodigoProprio() {
		LivroDeBordo livro = novoLivroAtivo(10000);
		CondutorHabilitado inativo = condutorValido().desabilitar();

		assertThatThrownBy(() -> livro.registrarSaida("k1", AUTOR_ID, inativo, new Hodometro(10000), RESERVA, GPS, AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.CONDUTOR_INATIVO);
	}

	@Test
	void deveRespeitarFusoAmericaSaoPauloNaValidadeDaCnh() {
		// 2026-12-25T01:00:00Z corresponde a 2026-12-24 22:00 em America/Sao_Paulo -> CNH de 24/12 ainda é válida!
		LivroDeBordo livro = novoLivroAtivo(10000);
		CondutorHabilitado condutor = new CondutorHabilitado(UUID.randomUUID(), "Noturno", HOJE, true);
		Instant vinteEDuasHorasBrasil = Instant.parse("2026-12-25T01:00:00Z");

		ResultadoRegistro resultado = livro.registrarSaida("k1", AUTOR_ID, condutor, new Hodometro(10000), RESERVA, GPS, vinteEDuasHorasBrasil);

		assertThat(resultado.eventosGerados()).hasSize(1);
	}

	@Test
	void devePermitirChegadaComCnhVencidaEmTransitoEmitindoAlerta() {
		LivroDeBordo livro = novoLivroAtivo(10000);
		CondutorHabilitado condutor = new CondutorHabilitado(UUID.randomUUID(), "Condutor", HOJE, true);
		livro.registrarSaida("k1", AUTOR_ID, condutor, new Hodometro(10000), RESERVA, GPS, AGORA);

		Instant diaSeguinte = Instant.parse("2026-12-25T08:00:00Z");
		ResultadoRegistro chegada = livro.registrarChegada("k2", AUTOR_ID, condutor, new Hodometro(10250), GPS, diaSeguinte);

		assertThat(chegada.alertasInternosAuditoria())
				.extracting(AlertaAuditoria::tipo)
				.containsExactly(TipoAlerta.CNH_VENCIDA_EM_TRANSITO);
		assertThat(livro.isViagemEmAndamento()).isFalse();
	}

	@Test
	void deveFecharViagemAnteriorAutomaticamenteAoRegistrarNovaSaida() {
		LivroDeBordo livro = novoLivroAtivo(10000);
		CondutorHabilitado condutorA = condutorValido();
		CondutorHabilitado condutorB = condutorValido();
		livro.registrarSaida("k1", AUTOR_ID, condutorA, new Hodometro(10000), RESERVA, GPS, AGORA);

		ResultadoRegistro novaSaida = livro.registrarSaida("k2", AUTOR_ID, condutorB, new Hodometro(10120), RESERVA, GPS, AGORA.plusSeconds(7200));

		assertThat(novaSaida.eventosGerados()).hasSize(2);
		ChegadaRegistrada autoFechamento = (ChegadaRegistrada) novaSaida.eventosGerados().get(0);
		assertThat(autoFechamento.origem()).isEqualTo(OrigemChegada.AUTOMATICA_POR_NOVA_SAIDA);
		assertThat(autoFechamento.condutorId()).isEqualTo(condutorA.id());
		assertThat(novaSaida.alertasInternosAuditoria())
				.extracting(AlertaAuditoria::tipo)
				.containsExactly(TipoAlerta.FECHAMENTO_AUTOMATICO_VIAGEM);
	}

	@Test
	void deveBloquearChegadaSemViagemAberta() {
		LivroDeBordo livro = novoLivroAtivo(10000);

		assertThatThrownBy(() -> livro.registrarChegada("k1", AUTOR_ID, condutorValido(), new Hodometro(10050), GPS, AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.CHEGADA_SEM_VIAGEM_ABERTA);
	}

	@Test
	void deveBloquearTodasOperacoesDeCampoEmVeiculoInativo() {
		LivroDeBordo inativo = new LivroDeBordo(UUID.randomUUID(), false, new Hodometro(10000));
		CondutorHabilitado condutor = condutorValido();

		assertThatThrownBy(() -> inativo.registrarSaida("k1", AUTOR_ID, condutor, new Hodometro(10000), RESERVA, GPS, AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.VEICULO_INATIVO);
		assertThatThrownBy(() -> inativo.registrarChegada("k2", AUTOR_ID, condutor, new Hodometro(10010), GPS, AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.VEICULO_INATIVO);
		assertThatThrownBy(() -> inativo.registrarAbastecimento("k3", AUTOR_ID, 20_000L, 600L, new ValorMonetarioAuditoria(12000L), new Hodometro(10010), GPS, AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.VEICULO_INATIVO);
		assertThatThrownBy(() -> inativo.registrarPedagio("k4", AUTOR_ID, new ValorMonetarioAuditoria(1500L), GPS, AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.VEICULO_INATIVO);
	}

	@Test
	void deveEmitirDivergenciaEManterHodometroEfetivoAteRetificacao() {
		LivroDeBordo livro = novoLivroAtivo(20000);
		CondutorHabilitado condutor = condutorValido();

		ResultadoRegistro saida = livro.registrarSaida("k1", AUTOR_ID, condutor, new Hodometro(19500), RESERVA, GPS, AGORA);

		assertThat(saida.eventosGerados()).hasSize(2);
		assertThat(saida.eventosGerados().get(1)).isInstanceOf(DivergenciaHodometroDetectada.class);
		assertThat(saida.alertasInternosAuditoria())
				.extracting(AlertaAuditoria::tipo)
				.containsExactly(TipoAlerta.DIVERGENCIA_HODOMETRO);
		assertThat(livro.getUltimoHodometroEfetivo()).isEqualTo(new Hodometro(20000));
	}

	@Test
	void deveConferirAritmeticaDeAbastecimentoComAritmeticaInteiraExata() {
		LivroDeBordo livro = novoLivroAtivo(10000);

		// Caso BDD: 33.33 L (33330 ml) * R$ 6,00 (600 centavos) = 19998 centavos (R$ 199,98)
		ResultadoRegistro ok = livro.registrarAbastecimento(
				"ab1", AUTOR_ID, 33_330L, 600L, new ValorMonetarioAuditoria(20003L), new Hodometro(10100), GPS, AGORA);
		assertThat(ok.alertasInternosAuditoria()).isEmpty();

		ResultadoRegistro divergente = livro.registrarAbastecimento(
				"ab2", AUTOR_ID, 33_330L, 600L, new ValorMonetarioAuditoria(20004L), new Hodometro(10110), GPS, AGORA.plusSeconds(60));
		assertThat(divergente.alertasInternosAuditoria())
				.extracting(AlertaAuditoria::tipo)
				.containsExactly(TipoAlerta.DISCREPANCIA_ARITMETICA_ABASTECIMENTO);
	}

	@Test
	void deveRejeitarAbastecimentoComVolumeOuPrecoNaoPositivo() {
		LivroDeBordo livro = novoLivroAtivo(10000);

		assertThatThrownBy(() -> livro.registrarAbastecimento("ab1", AUTOR_ID, 0L, 600L, new ValorMonetarioAuditoria(0L), new Hodometro(10100), GPS, AGORA))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> livro.registrarAbastecimento("ab2", AUTOR_ID, 1000L, 0L, new ValorMonetarioAuditoria(0L), new Hodometro(10100), GPS, AGORA))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void deveRegistrarPedagioSemExigirHodometro() {
		LivroDeBordo livro = novoLivroAtivo(10000);

		ResultadoRegistro res = livro.registrarPedagio("ped1", AUTOR_ID, new ValorMonetarioAuditoria(1450L), new LeituraGps.Indisponivel(), AGORA);

		assertThat(res.eventosGerados()).hasSize(1);
		assertThat(res.eventosGerados().getFirst()).isInstanceOf(PedagioRegistrado.class);
		assertThat(livro.getUltimoHodometroEfetivo()).isEqualTo(new Hodometro(10000));
	}

	@Test
	void devePermitirRetificacaoExclusivaDaGestaoEAtualizarHodometroEfetivo() {
		LivroDeBordo livro = novoLivroAtivo(20000);
		ResultadoRegistro saida = livro.registrarSaida("k1", AUTOR_ID, condutorValido(), new Hodometro(19500), RESERVA, GPS, AGORA);
		UUID eventoOriginalId = saida.eventosGerados().getFirst().id();

		ResultadoRegistro ret = livro.registrarRetificacao(
				"ret1", AUTOR_ID, LivroDeBordo.PAPEL_GESTAO_FROTA, eventoOriginalId, new Hodometro(19500), "Erro de digitação confirmado pela gestão", AGORA.plusSeconds(120));

		assertThat(ret.eventosGerados().getFirst()).isInstanceOf(EventoRetificado.class);
		assertThat(livro.getUltimoHodometroEfetivo()).isEqualTo(new Hodometro(19500));
	}

	@Test
	void deveBloquearRetificacaoSemPermissaoOuComEventoInexistenteOuMotivoCurto() {
		LivroDeBordo livro = novoLivroAtivo(10000);
		ResultadoRegistro saida = livro.registrarSaida("k1", AUTOR_ID, condutorValido(), new Hodometro(10000), RESERVA, GPS, AGORA);
		UUID eventoId = saida.eventosGerados().getFirst().id();

		assertThatThrownBy(() -> livro.registrarRetificacao("r1", AUTOR_ID, "ROLE_SERVIDOR", eventoId, new Hodometro(10005), "Motivo válido", AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.RETIFICACAO_NAO_AUTORIZADA);

		assertThatThrownBy(() -> livro.registrarRetificacao("r2", AUTOR_ID, LivroDeBordo.PAPEL_GESTAO_FROTA, UUID.randomUUID(), new Hodometro(10005), "Motivo válido", AGORA))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.EVENTO_REFERENCIADO_INEXISTENTE);

		assertThatThrownBy(() -> livro.registrarRetificacao("r3", AUTOR_ID, LivroDeBordo.PAPEL_GESTAO_FROTA, eventoId, new Hodometro(10005), "abc", AGORA))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void deveReaproveitarIdempotencyKeyEmTodasOperacoesERejeitarConflitoOuChaveVazia() {
		LivroDeBordo livro = novoLivroAtivo(10000);
		CondutorHabilitado condutor = condutorValido();

		assertThatThrownBy(() -> livro.registrarSaida("   ", AUTOR_ID, condutor, new Hodometro(10000), RESERVA, GPS, AGORA))
				.isInstanceOf(IllegalArgumentException.class);

		ResultadoRegistro saida = livro.registrarSaida("k-saida", AUTOR_ID, condutor, new Hodometro(10000), RESERVA, GPS, AGORA);
		assertThat(livro.registrarSaida("k-saida", AUTOR_ID, condutor, new Hodometro(10000), RESERVA, GPS, AGORA.plusSeconds(5)).idempotenteReaproveitado()).isTrue();
		assertThatThrownBy(() -> livro.registrarSaida("k-saida", AUTOR_ID, condutor, new Hodometro(10050), RESERVA, GPS, AGORA.plusSeconds(10)))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.IDEMPOTENCY_CONFLICT);

		livro.registrarChegada("k-chegada", AUTOR_ID, condutor, new Hodometro(10080), GPS, AGORA.plusSeconds(20));
		assertThat(livro.registrarChegada("k-chegada", AUTOR_ID, condutor, new Hodometro(10080), GPS, AGORA.plusSeconds(25)).idempotenteReaproveitado()).isTrue();

		livro.registrarAbastecimento("k-abast", AUTOR_ID, 30_000L, 600L, new ValorMonetarioAuditoria(18000L), new Hodometro(10090), GPS, AGORA.plusSeconds(30));
		assertThat(livro.registrarAbastecimento("k-abast", AUTOR_ID, 30_000L, 600L, new ValorMonetarioAuditoria(18000L), new Hodometro(10090), GPS, AGORA.plusSeconds(35)).idempotenteReaproveitado()).isTrue();

		livro.registrarPedagio("k-ped", AUTOR_ID, new ValorMonetarioAuditoria(1200L), GPS, AGORA.plusSeconds(40));
		assertThat(livro.registrarPedagio("k-ped", AUTOR_ID, new ValorMonetarioAuditoria(1200L), GPS, AGORA.plusSeconds(45)).idempotenteReaproveitado()).isTrue();

		UUID eventoId = saida.eventosGerados().getFirst().id();
		livro.registrarRetificacao("k-ret", AUTOR_ID, LivroDeBordo.PAPEL_GESTAO_FROTA, eventoId, new Hodometro(10095), "Ajuste de auditoria", AGORA.plusSeconds(50));
		assertThat(livro.registrarRetificacao("k-ret", AUTOR_ID, LivroDeBordo.PAPEL_GESTAO_FROTA, eventoId, new Hodometro(10095), "Ajuste de auditoria", AGORA.plusSeconds(55)).idempotenteReaproveitado()).isTrue();
	}
}
