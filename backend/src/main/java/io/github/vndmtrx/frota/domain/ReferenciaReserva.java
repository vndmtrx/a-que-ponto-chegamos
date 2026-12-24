package io.github.vndmtrx.frota.domain;

import java.util.Objects;
import java.util.UUID;

public sealed interface ReferenciaReserva {

	record Externa(String codigo) implements ReferenciaReserva {
		public Externa {
			if (codigo == null || codigo.isBlank()) {
				throw new IllegalArgumentException("Código de reserva externa não pode ser vazio.");
			}
		}
	}

	record UsoSetorial(UUID setorId) implements ReferenciaReserva {
		public UsoSetorial {
			Objects.requireNonNull(setorId, "setorId é obrigatório para uso setorial");
		}
	}
}
