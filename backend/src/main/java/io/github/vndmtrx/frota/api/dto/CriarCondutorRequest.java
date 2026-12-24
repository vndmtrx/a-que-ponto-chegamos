package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record CriarCondutorRequest(
		@NotBlank(message = "nome é obrigatório")
		String nome,
		@NotBlank(message = "matriculaCorporativa é obrigatória")
		String matriculaCorporativa,
		@NotNull(message = "validadeCnh é obrigatória")
		LocalDate validadeCnh
) {
}
