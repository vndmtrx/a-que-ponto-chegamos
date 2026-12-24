package io.github.vndmtrx.frota.api.dto;

import java.util.UUID;

public record CondutorPublicoResponse(
		UUID condutorId,
		String nome,
		String matriculaCorporativa,
		boolean habilitado
) {
}
