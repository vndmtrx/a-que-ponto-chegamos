package io.github.vndmtrx.frota.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record EventoLedgerResumo(
		UUID eventoId,
		UUID veiculoId,
		TipoEventoDto tipoEvento,
		Instant registradoEm,
		Integer hodometro,
		boolean divergenciaPendente,
		@JsonInclude(JsonInclude.Include.NON_NULL) String placa,
		@JsonInclude(JsonInclude.Include.NON_NULL) String detalheAuditoria,
		@JsonInclude(JsonInclude.Include.NON_NULL) UUID eventoReferenciadoId,
		@JsonInclude(JsonInclude.Include.NON_NULL) String motivoRetificacao,
		@JsonInclude(JsonInclude.Include.NON_NULL) String origemChegada,
		@JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal litros,
		@JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal precoPorLitro,
		@JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal valorTotal
) {
	public static EventoLedgerResumo simples(
			UUID eventoId,
			UUID veiculoId,
			TipoEventoDto tipoEvento,
			Instant registradoEm,
			Integer hodometro,
			boolean divergenciaPendente
	) {
		return new EventoLedgerResumo(
				eventoId,
				veiculoId,
				tipoEvento,
				registradoEm,
				hodometro,
				divergenciaPendente,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null
		);
	}
}
