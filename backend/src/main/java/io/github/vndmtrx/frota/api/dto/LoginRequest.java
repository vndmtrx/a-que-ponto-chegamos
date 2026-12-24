package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
		@NotBlank(message = "usuario é obrigatório")
		@Size(min = 2, message = "usuario deve ter ao menos 2 caracteres")
		String usuario,
		@NotBlank(message = "senha é obrigatória")
		@Size(min = 1, message = "senha é obrigatória")
		String senha
) {
}
