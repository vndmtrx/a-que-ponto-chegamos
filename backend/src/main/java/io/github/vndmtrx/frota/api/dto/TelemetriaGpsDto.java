package io.github.vndmtrx.frota.api.dto;

import io.github.vndmtrx.frota.domain.LeituraGps;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record TelemetriaGpsDto(
		@NotBlank(message = "status de telemetriaGps é obrigatório")
		@Pattern(regexp = "CAPTURADA|INDISPONIVEL|NEGADA", message = "status GPS deve ser CAPTURADA, INDISPONIVEL ou NEGADA")
		String status,
		Double latitude,
		Double longitude,
		Double accuracyMeters
) {
	public LeituraGps toDomain() {
		return switch (status) {
			case "CAPTURADA" -> {
				if (latitude == null || longitude == null || accuracyMeters == null) {
					throw new IllegalArgumentException("Coordenadas e precisão são obrigatórias quando status GPS é CAPTURADA.");
				}
				yield new LeituraGps.Capturada(latitude, longitude, accuracyMeters);
			}
			case "INDISPONIVEL" -> new LeituraGps.Indisponivel();
			case "NEGADA" -> new LeituraGps.Negada();
			default -> throw new IllegalArgumentException("Status de telemetria GPS inválido: " + status);
		};
	}
}
