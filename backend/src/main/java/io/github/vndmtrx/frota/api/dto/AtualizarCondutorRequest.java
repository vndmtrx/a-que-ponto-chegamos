package io.github.vndmtrx.frota.api.dto;

import java.time.LocalDate;

public record AtualizarCondutorRequest(
		LocalDate validadeCnh,
		Boolean habilitado
) {
}
