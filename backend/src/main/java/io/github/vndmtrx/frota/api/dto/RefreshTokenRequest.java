package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenRequest(
		@NotBlank(message = "refreshToken é obrigatório")
		@Size(min = 16, message = "refreshToken inválido")
		String refreshToken
) {
}
