package io.github.vndmtrx.frota.api.dto;

import java.util.UUID;

public record VeiculoGestaoResponse(
		UUID veiculoId,
		String placa,
		String modelo,
		String setor,
		String status,
		String qrCodeUrl
) {
}
