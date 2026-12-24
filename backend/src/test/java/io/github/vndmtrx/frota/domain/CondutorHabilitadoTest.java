package io.github.vndmtrx.frota.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CondutorHabilitadoTest {

	@Test
	void devePermitirSaidaQuandoAtivoECnhValidaNoDiaDoVencimento() {
		LocalDate hoje = LocalDate.of(2026, 12, 24);
		CondutorHabilitado condutor = new CondutorHabilitado(UUID.randomUUID(), "Maria", hoje, true);

		assertThat(condutor.cnhValidaEm(hoje)).isTrue();
		assertThat(condutor.podeIniciarSaidaEm(hoje)).isTrue();
	}

	@Test
	void deveBloquearSaidaQuandoCnhExpiradaOuCondutorDesabilitado() {
		LocalDate hoje = LocalDate.of(2026, 12, 24);
		CondutorHabilitado expirado = new CondutorHabilitado(UUID.randomUUID(), "João", hoje.minusDays(1), true);
		CondutorHabilitado inativo = new CondutorHabilitado(UUID.randomUUID(), "Ana", hoje.plusDays(30), true).desabilitar();

		assertThat(expirado.cnhValidaEm(hoje)).isFalse();
		assertThat(expirado.podeIniciarSaidaEm(hoje)).isFalse();
		assertThat(inativo.ativo()).isFalse();
		assertThat(inativo.podeIniciarSaidaEm(hoje)).isFalse();
	}

	@Test
	void deveRejeitarNomeEmBrancoOuNulo() {
		LocalDate hoje = LocalDate.of(2026, 12, 24);
		assertThatThrownBy(() -> new CondutorHabilitado(UUID.randomUUID(), "   ", hoje, true))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CondutorHabilitado(UUID.randomUUID(), null, hoje, true))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
