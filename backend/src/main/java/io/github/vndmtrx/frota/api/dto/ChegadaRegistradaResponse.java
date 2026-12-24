package io.github.vndmtrx.frota.api.dto;

import java.time.Instant;
import java.util.UUID;

public record ChegadaRegistradaResponse(
		UUID eventoId,
		UUID veiculoId,
		Instant registradoEm,
		boolean divergenciaHodometroDetectada,
		boolean alertaCnhVencidaEmTransito
) {
}
