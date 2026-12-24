package io.github.vndmtrx.frota.application;

import io.github.vndmtrx.frota.api.dto.DomainErrorCode;

public class ResourceNotFoundException extends RuntimeException {

	private final DomainErrorCode errorCode;

	public ResourceNotFoundException(DomainErrorCode errorCode, String message) {
		super(message);
		this.errorCode = errorCode;
	}

	public DomainErrorCode getErrorCode() {
		return errorCode;
	}
}
