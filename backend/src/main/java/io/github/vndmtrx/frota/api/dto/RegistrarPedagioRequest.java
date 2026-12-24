package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RegistrarPedagioRequest(
		@NotNull(message = "valorPago é obrigatório")
		@DecimalMin(value = "0", inclusive = false, message = "valorPago deve ser maior que zero")
		BigDecimal valorPago,
		@NotBlank(message = "praca é obrigatória")
		@Size(min = 2, max = 120, message = "praca deve ter entre 2 e 120 caracteres")
		String praca,
		@NotNull(message = "telemetriaGps é obrigatória")
		@Valid
		TelemetriaGpsDto telemetriaGps
) {
}
