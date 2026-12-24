package io.github.vndmtrx.frota.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public sealed interface EventoLedger {

	UUID id();
	UUID veiculoId();
	UUID autorLancamentoId();
	Instant registradoEmServidor();

	enum OrigemChegada {
		MANUAL,
		AUTOMATICA_POR_NOVA_SAIDA
	}

	record SaidaRegistrada(
			UUID id,
			UUID veiculoId,
			UUID autorLancamentoId,
			UUID condutorId,
			Hodometro hodometro,
			ReferenciaReserva referenciaReserva,
			LeituraGps leituraGps,
			Instant registradoEmServidor
	) implements EventoLedger {
	}

	record ChegadaRegistrada(
			UUID id,
			UUID veiculoId,
			UUID autorLancamentoId,
			UUID condutorId,
			Hodometro hodometro,
			OrigemChegada origem,
			LeituraGps leituraGps,
			Instant registradoEmServidor
	) implements EventoLedger {
	}

	record AbastecimentoRegistrado(
			UUID id,
			UUID veiculoId,
			UUID autorLancamentoId,
			Hodometro hodometro,
			long mililitros,
			long precoPorLitroCentavos,
			ValorMonetarioAuditoria valorTotalInformado,
			LeituraGps leituraGps,
			Instant registradoEmServidor
	) implements EventoLedger {
	}

	record PedagioRegistrado(
			UUID id,
			UUID veiculoId,
			UUID autorLancamentoId,
			ValorMonetarioAuditoria valorPago,
			LeituraGps leituraGps,
			Instant registradoEmServidor
	) implements EventoLedger {
	}

	record DivergenciaHodometroDetectada(
			UUID id,
			UUID veiculoId,
			UUID autorLancamentoId,
			UUID eventoAnteriorId,
			UUID eventoNovoId,
			Hodometro hodometroAnterior,
			Hodometro hodometroInformado,
			Instant registradoEmServidor
	) implements EventoLedger {
	}

	record EventoRetificado(
			UUID id,
			UUID veiculoId,
			UUID autorLancamentoId,
			UUID eventoReferenciadoId,
			Hodometro novoHodometroEfetivo,
			String motivo,
			Instant registradoEmServidor
	) implements EventoLedger {
		public EventoRetificado {
			Objects.requireNonNull(eventoReferenciadoId, "eventoReferenciadoId é obrigatório");
			Objects.requireNonNull(novoHodometroEfetivo, "novoHodometroEfetivo é obrigatório");
			if (motivo == null || motivo.trim().length() < 5) {
				throw new IllegalArgumentException("Motivo da retificação deve ter ao menos 5 caracteres.");
			}
		}
	}
}
