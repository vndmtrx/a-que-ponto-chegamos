package io.github.vndmtrx.frota.api.dto;

import java.time.Instant;
import java.util.UUID;

public record SaidaRegistradaResponse(
		UUID eventoId,
		UUID veiculoId,
		Instant registradoEm,
		boolean autoFechamentoAplicado,
		boolean divergenciaHodometroDetectada
) {
}
