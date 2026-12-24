package io.github.vndmtrx.frota.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProblemDetailResponse(
		String type,
		String title,
		int status,
		String detail,
		String instance,
		DomainErrorCode errorCode,
		List<ViolationDto> violations
) {
	public record ViolationDto(String field, String message) {
	}
}
