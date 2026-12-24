package io.github.vndmtrx.frota.api.dto;

import java.time.LocalDate;
import java.util.UUID;

public record CondutorResponse(
		UUID condutorId,
		String nome,
		String matriculaCorporativa,
		LocalDate validadeCnh,
		boolean habilitado
) {
}
