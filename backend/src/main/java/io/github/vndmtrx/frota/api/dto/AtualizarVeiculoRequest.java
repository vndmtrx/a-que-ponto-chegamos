package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AtualizarVeiculoRequest(
		@Size(min = 7, max = 8, message = "placa deve ter entre 7 e 8 caracteres")
		String placa,
		@Size(min = 2, max = 80, message = "setor deve ter entre 2 e 80 caracteres")
		String setor,
		@Pattern(regexp = "ATIVO|INATIVO", message = "status deve ser ATIVO ou INATIVO")
		String status
) {
}
