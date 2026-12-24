package io.github.vndmtrx.frota.application;

import io.github.vndmtrx.frota.api.dto.DomainErrorCode;

public class CondutorBloqueadoApiException extends RuntimeException {

	private final DomainErrorCode errorCode;

	public CondutorBloqueadoApiException(DomainErrorCode errorCode, String message) {
		super(message);
		this.errorCode = errorCode;
	}

	public DomainErrorCode getErrorCode() {
		return errorCode;
	}
}
