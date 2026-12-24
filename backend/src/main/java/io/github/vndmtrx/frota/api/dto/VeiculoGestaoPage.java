package io.github.vndmtrx.frota.api.dto;

import java.util.List;

public record VeiculoGestaoPage(
		List<VeiculoGestaoResponse> content,
		PageMeta meta
) {
}
