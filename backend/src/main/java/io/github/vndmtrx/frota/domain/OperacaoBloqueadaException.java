package io.github.vndmtrx.frota.domain;

import java.util.Objects;

public class OperacaoBloqueadaException extends RuntimeException {

	private final CodigoErroDominio errorCode;

	public OperacaoBloqueadaException(CodigoErroDominio errorCode, String message) {
		super(message);
		this.errorCode = Objects.requireNonNull(errorCode, "errorCode é obrigatório");
	}

	public CodigoErroDominio getErrorCode() {
		return errorCode;
	}
}
