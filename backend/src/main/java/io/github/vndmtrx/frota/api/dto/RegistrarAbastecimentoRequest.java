package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RegistrarAbastecimentoRequest(
		@NotNull(message = "hodometro é obrigatório")
		@Min(value = 0, message = "hodometro não pode ser negativo")
		Integer hodometro,
		@NotNull(message = "litros é obrigatório")
		@DecimalMin(value = "0", inclusive = false, message = "litros deve ser maior que zero")
		BigDecimal litros,
		@NotNull(message = "precoPorLitro é obrigatório")
		@DecimalMin(value = "0", inclusive = false, message = "precoPorLitro deve ser maior que zero")
		BigDecimal precoPorLitro,
		@NotNull(message = "valorTotal é obrigatório")
		@DecimalMin(value = "0", inclusive = false, message = "valorTotal deve ser maior que zero")
		BigDecimal valorTotal,
		@Size(max = 120, message = "posto deve ter no máximo 120 caracteres")
		String posto,
		@NotNull(message = "telemetriaGps é obrigatória")
		@Valid
		TelemetriaGpsDto telemetriaGps
) {
}
