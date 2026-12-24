package io.github.vndmtrx.frota.security;

import io.github.vndmtrx.frota.api.dto.DomainErrorCode;

public class AuthException extends RuntimeException {

	private final DomainErrorCode errorCode;
	private final int httpStatus;

	public AuthException(DomainErrorCode errorCode, int httpStatus, String message) {
		super(message);
		this.errorCode = errorCode;
		this.httpStatus = httpStatus;
	}

	public DomainErrorCode getErrorCode() {
		return errorCode;
	}

	public int getHttpStatus() {
		return httpStatus;
	}
}
