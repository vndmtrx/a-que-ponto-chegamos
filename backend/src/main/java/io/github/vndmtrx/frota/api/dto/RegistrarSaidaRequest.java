package io.github.vndmtrx.frota.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record RegistrarSaidaRequest(
		@NotNull(message = "condutorHabilitadoId é obrigatório")
		UUID condutorHabilitadoId,
		@Size(max = 64, message = "referenciaReserva deve ter no máximo 64 caracteres")
		String referenciaReserva,
		@NotBlank(message = "origem é obrigatória")
		@Size(min = 2, max = 120, message = "origem deve ter entre 2 e 120 caracteres")
		String origem,
		@NotBlank(message = "destinoPrevisto é obrigatório")
		@Size(min = 2, max = 120, message = "destinoPrevisto deve ter entre 2 e 120 caracteres")
		String destinoPrevisto,
		@NotNull(message = "hodometro é obrigatório")
		@Min(value = 0, message = "hodometro não pode ser negativo")
		Integer hodometro,
		@NotNull(message = "telemetriaGps é obrigatória")
		@Valid
		TelemetriaGpsDto telemetriaGps
) {
}
