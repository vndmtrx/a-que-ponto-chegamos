package io.github.vndmtrx.frota.domain;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record CondutorHabilitado(UUID id, String nome, LocalDate validadeCnh, boolean ativo) {

	public CondutorHabilitado {
		Objects.requireNonNull(id, "id do condutor é obrigatório");
		if (nome == null || nome.isBlank()) {
			throw new IllegalArgumentException("nome do condutor é obrigatório");
		}
		Objects.requireNonNull(validadeCnh, "validade da CNH é obrigatória");
	}

	public boolean cnhValidaEm(LocalDate dataReferencia) {
		Objects.requireNonNull(dataReferencia, "dataReferencia é obrigatória");
		return !validadeCnh.isBefore(dataReferencia);
	}

	public boolean podeIniciarSaidaEm(LocalDate dataReferencia) {
		return ativo && cnhValidaEm(dataReferencia);
	}

	public CondutorHabilitado desabilitar() {
		return new CondutorHabilitado(id, nome, validadeCnh, false);
	}
}
