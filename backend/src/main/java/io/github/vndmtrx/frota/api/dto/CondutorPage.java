package io.github.vndmtrx.frota.api.dto;

import java.util.List;

public record CondutorPage(
		List<CondutorResponse> content,
		PageMeta meta
) {
}
