package io.github.vndmtrx.frota.domain;

import io.github.vndmtrx.frota.domain.EventoLedger.AbastecimentoRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.ChegadaRegistrada;
import io.github.vndmtrx.frota.domain.EventoLedger.DivergenciaHodometroDetectada;
import io.github.vndmtrx.frota.domain.EventoLedger.EventoRetificado;
import io.github.vndmtrx.frota.domain.EventoLedger.OrigemChegada;
import io.github.vndmtrx.frota.domain.EventoLedger.PedagioRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.SaidaRegistrada;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LivroDeBordoReconstituicaoTest {

	private static final UUID VEICULO_ID = UUID.randomUUID();
	private static final UUID AUTOR_ID = UUID.randomUUID();
	private static final UUID CONDUTOR_A_ID = UUID.randomUUID();
	private static final UUID CONDUTOR_B_ID = UUID.randomUUID();
	private static final Instant T0 = Instant.parse("2026-12-24T10:00:00Z");
	private static final ReferenciaReserva RESERVA = new ReferenciaReserva.UsoSetorial(UUID.randomUUID());
	private static final LeituraGps GPS = new LeituraGps.Indisponivel();

	@Test
	void deveReconstituirHistoricoVazioUsandoFusoPadrao() {
		LivroDeBordo livro = LivroDeBordo.reconstituir(VEICULO_ID, true, new Hodometro(42100), List.of());

		assertThat(livro.getEventos()).isEmpty();
		assertThat(livro.isViagemEmAndamento()).isFalse();
		assertThat(livro.getUltimoHodometroEfetivo()).isEqualTo(new Hodometro(42100));
	}

	@Test
	void deveReconstituirCicloCompletoComDivergenciaPedagioAbastecimentoERetificacao() {
		UUID saida1Id = UUID.randomUUID();
		UUID chegada1Id = UUID.randomUUID();
		UUID abastId = UUID.randomUUID();
		UUID divergId = UUID.randomUUID();
		UUID pedagioId = UUID.randomUUID();
		UUID retifId = UUID.randomUUID();
		UUID saida2Id = UUID.randomUUID();

		List<EventoLedger> historico = List.of(
				new SaidaRegistrada(saida1Id, VEICULO_ID, AUTOR_ID, CONDUTOR_A_ID, new Hodometro(10000), RESERVA, GPS, T0),
				new ChegadaRegistrada(chegada1Id, VEICULO_ID, AUTOR_ID, CONDUTOR_A_ID, new Hodometro(10100), OrigemChegada.MANUAL, GPS, T0.plusSeconds(60)),
				new AbastecimentoRegistrado(abastId, VEICULO_ID, AUTOR_ID, new Hodometro(10050), 20_000L, 600L, new ValorMonetarioAuditoria(12_000L), GPS, T0.plusSeconds(120)),
				new DivergenciaHodometroDetectada(divergId, VEICULO_ID, AUTOR_ID, chegada1Id, abastId, new Hodometro(10100), new Hodometro(10050), T0.plusSeconds(120)),
				new PedagioRegistrado(pedagioId, VEICULO_ID, AUTOR_ID, new ValorMonetarioAuditoria(1480L), GPS, T0.plusSeconds(180)),
				new EventoRetificado(retifId, VEICULO_ID, AUTOR_ID, abastId, new Hodometro(10090), "Correção após conferência", T0.plusSeconds(240)),
				new SaidaRegistrada(saida2Id, VEICULO_ID, AUTOR_ID, CONDUTOR_B_ID, new Hodometro(10095), RESERVA, GPS, T0.plusSeconds(300))
		);

		LivroDeBordo livro = LivroDeBordo.reconstituir(
				VEICULO_ID,
				true,
				new Hodometro(9900),
				ZoneId.of("America/Sao_Paulo"),
				historico
		);

		assertThat(livro.getEventos()).hasSize(7);
		assertThat(livro.isViagemEmAndamento()).isTrue();
		assertThat(livro.getUltimoHodometroEfetivo()).isEqualTo(new Hodometro(10095));

		// Garante que condutorViagemAtualId foi preservado para auto-fechamento na próxima saída
		CondutorHabilitado condutorNovo = new CondutorHabilitado(UUID.randomUUID(), "Novo", LocalDate.of(2028, 1, 1), true);
		ResultadoRegistro novaSaida = livro.registrarSaida(
				"key-auto",
				AUTOR_ID,
				condutorNovo,
				new Hodometro(10090),
				RESERVA,
				GPS,
				T0.plusSeconds(360)
		);
		ChegadaRegistrada fechamentoAuto = (ChegadaRegistrada) novaSaida.eventosGerados().get(0);
		assertThat(fechamentoAuto.origem()).isEqualTo(OrigemChegada.AUTOMATICA_POR_NOVA_SAIDA);
		assertThat(fechamentoAuto.condutorId()).isEqualTo(CONDUTOR_B_ID);

		// Garante que ultimoEventoHodometroId foi preservado em saida2Id ao detectar divergência
		DivergenciaHodometroDetectada novaDivergencia = novaSaida.eventosGerados().stream()
				.filter(DivergenciaHodometroDetectada.class::isInstance)
				.map(DivergenciaHodometroDetectada.class::cast)
				.findFirst()
				.orElseThrow();
		assertThat(novaDivergencia.eventoAnteriorId()).isEqualTo(saida2Id);
	}

	@Test
	void deveAtualizarHodometroEfetivoNaReconstituicaoQuandoAbastecimentoOuChegadaForemMaioresEIgnorarSaidaMenor() {
		UUID saidaId = UUID.randomUUID();
		UUID abastId = UUID.randomUUID();
		UUID chegadaId = UUID.randomUUID();
		UUID retifId = UUID.randomUUID();

		List<EventoLedger> historico = List.of(
				new SaidaRegistrada(saidaId, VEICULO_ID, AUTOR_ID, CONDUTOR_A_ID, new Hodometro(9500), RESERVA, GPS, T0),
				new AbastecimentoRegistrado(abastId, VEICULO_ID, AUTOR_ID, new Hodometro(10200), 10_000L, 500L, new ValorMonetarioAuditoria(5_000L), GPS, T0.plusSeconds(30)),
				new ChegadaRegistrada(chegadaId, VEICULO_ID, AUTOR_ID, CONDUTOR_A_ID, new Hodometro(10150), OrigemChegada.MANUAL, GPS, T0.plusSeconds(60)),
				new EventoRetificado(retifId, VEICULO_ID, AUTOR_ID, saidaId, new Hodometro(10300), "Ajuste final", T0.plusSeconds(90))
		);

		LivroDeBordo livro = LivroDeBordo.reconstituir(VEICULO_ID, true, new Hodometro(10000), historico);

		assertThat(livro.isViagemEmAndamento()).isFalse();
		assertThat(livro.getUltimoHodometroEfetivo()).isEqualTo(new Hodometro(10300));

		// Próxima saída com hodômetro menor aponta para o retifId como último evento de hodômetro efetivo
		CondutorHabilitado condutor = new CondutorHabilitado(CONDUTOR_A_ID, "Condutor", LocalDate.of(2028, 1, 1), true);
		ResultadoRegistro res = livro.registrarSaida("k-div", AUTOR_ID, condutor, new Hodometro(10250), RESERVA, GPS, T0.plusSeconds(120));
		DivergenciaHodometroDetectada div = (DivergenciaHodometroDetectada) res.eventosGerados().get(1);
		assertThat(div.eventoAnteriorId()).isEqualTo(retifId);

		// Chegada após abertura e antes sem condutor anterior limpo
		LivroDeBordo aposChegada = LivroDeBordo.reconstituir(
				VEICULO_ID,
				true,
				new Hodometro(10000),
				List.of(
						new SaidaRegistrada(saidaId, VEICULO_ID, AUTOR_ID, CONDUTOR_A_ID, new Hodometro(10000), RESERVA, GPS, T0),
						new ChegadaRegistrada(chegadaId, VEICULO_ID, AUTOR_ID, CONDUTOR_A_ID, new Hodometro(10050), OrigemChegada.MANUAL, GPS, T0.plusSeconds(10))
				)
		);
		assertThat(aposChegada.getUltimoHodometroEfetivo()).isEqualTo(new Hodometro(10050));
		assertThatThrownBy(() -> aposChegada.registrarChegada("k-err", AUTOR_ID, condutor, new Hodometro(10060), GPS, T0.plusSeconds(20)))
				.isInstanceOf(OperacaoBloqueadaException.class)
				.extracting("errorCode")
				.isEqualTo(CodigoErroDominio.CHEGADA_SEM_VIAGEM_ABERTA);
	}

	@Test
	void deveValidarEntradasInvalidasNaReconstituicao() {
		assertThatThrownBy(() -> LivroDeBordo.reconstituir(VEICULO_ID, true, new Hodometro(1000), null))
				.isInstanceOf(NullPointerException.class);

		assertThatThrownBy(() -> LivroDeBordo.reconstituir(VEICULO_ID, true, new Hodometro(1000), Arrays.asList((EventoLedger) null)))
				.isInstanceOf(NullPointerException.class);

		EventoLedger outroVeiculo = new PedagioRegistrado(
				UUID.randomUUID(),
				UUID.randomUUID(),
				AUTOR_ID,
				new ValorMonetarioAuditoria(500L),
				GPS,
				T0
		);
		assertThatThrownBy(() -> LivroDeBordo.reconstituir(VEICULO_ID, true, new Hodometro(1000), List.of(outroVeiculo)))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
