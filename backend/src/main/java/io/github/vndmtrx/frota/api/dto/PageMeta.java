package io.github.vndmtrx.frota.api.dto;

public record PageMeta(
		int page,
		int size,
		long totalElements,
		int totalPages
) {
}
