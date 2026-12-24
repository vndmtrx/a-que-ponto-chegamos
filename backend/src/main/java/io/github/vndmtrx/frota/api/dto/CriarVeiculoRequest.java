package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CriarVeiculoRequest(
		@NotBlank(message = "placa é obrigatória")
		@Size(min = 7, max = 8, message = "placa deve ter entre 7 e 8 caracteres")
		String placa,
		@NotBlank(message = "modelo é obrigatório")
		@Size(min = 2, max = 80, message = "modelo deve ter entre 2 e 80 caracteres")
		String modelo,
		@NotBlank(message = "setor é obrigatório")
		@Size(min = 2, max = 80, message = "setor deve ter entre 2 e 80 caracteres")
		String setor
) {
}
