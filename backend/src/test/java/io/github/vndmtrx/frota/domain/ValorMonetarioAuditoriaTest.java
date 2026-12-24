package io.github.vndmtrx.frota.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValorMonetarioAuditoriaTest {

	@Test
	void deveAceitarZeroEValoresPositivos() {
		assertThat(new ValorMonetarioAuditoria(0).centavos()).isZero();
		assertThat(new ValorMonetarioAuditoria(25000).centavos()).isEqualTo(25000);
	}

	@Test
	void deveRejeitarValorNegativo() {
		assertThatThrownBy(() -> new ValorMonetarioAuditoria(-1))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@ParameterizedTest(name = "informado={0} vs esperado={1} -> excede={2}, diff={3}")
	@CsvSource({
			"10000, 10000, false, 0",
			"10005, 10000, false, 5",
			"9995,  10000, false, 5",
			"10006, 10000, true,  6",
			"9994,  10000, true,  6"
	})
	void deveRespeitarToleranciaExataDeCincoCentavos(long informado, long esperado, boolean excede, long diffEsperada) {
		ValorMonetarioAuditoria valorInformado = new ValorMonetarioAuditoria(informado);
		ValorMonetarioAuditoria valorEsperado = new ValorMonetarioAuditoria(esperado);

		assertThat(valorInformado.excedeTolerancia(valorEsperado)).isEqualTo(excede);
		assertThat(valorInformado.diferencaAbsolutaCentavos(valorEsperado)).isEqualTo(diffEsperada);
	}
}
