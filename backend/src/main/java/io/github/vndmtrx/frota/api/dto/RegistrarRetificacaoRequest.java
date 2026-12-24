package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegistrarRetificacaoRequest(
		@NotBlank(message = "motivo é obrigatório")
		@Size(min = 5, max = 300, message = "motivo deve ter entre 5 e 300 caracteres")
		String motivo,
		@NotNull(message = "novoHodometro é obrigatório")
		@Min(value = 0, message = "novoHodometro não pode ser negativo")
		Integer novoHodometro
) {
}
