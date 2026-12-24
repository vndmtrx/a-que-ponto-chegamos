package io.github.vndmtrx.frota.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HodometroTest {

	@Test
	void deveAceitarHodometroZeroOuPositivo() {
		assertThat(new Hodometro(0).km()).isZero();
		assertThat(new Hodometro(45200).km()).isEqualTo(45200);
	}

	@Test
	void deveRejeitarHodometroNegativo() {
		assertThatThrownBy(() -> new Hodometro(-1))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("-1");
	}

	@Test
	void deveCompararCorretamenteQuandoMenorIgualOuMaior() {
		Hodometro atual = new Hodometro(1000);
		assertThat(new Hodometro(999).ehMenorQue(atual)).isTrue();
		assertThat(new Hodometro(1000).ehMenorQue(atual)).isFalse();
		assertThat(new Hodometro(1001).ehMenorQue(atual)).isFalse();
	}
}
