package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegistrarChegadaRequest(
		@NotNull(message = "hodometro é obrigatório")
		@Min(value = 0, message = "hodometro não pode ser negativo")
		Integer hodometro,
		@Size(max = 255, message = "observacao deve ter no máximo 255 caracteres")
		String observacao,
		@NotNull(message = "telemetriaGps é obrigatória")
		@Valid
		TelemetriaGpsDto telemetriaGps
) {
}
