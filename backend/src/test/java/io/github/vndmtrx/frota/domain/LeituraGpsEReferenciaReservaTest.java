package io.github.vndmtrx.frota.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeituraGpsEReferenciaReservaTest {

	@Test
	void deveAceitarLeituraGpsCapturadaComAccuracyPositiva() {
		LeituraGps gps = new LeituraGps.Capturada(-23.5505, -46.6333, 12.5);
		assertThat(gps).isInstanceOf(LeituraGps.Capturada.class);
	}

	@Test
	void deveRejeitarLeituraGpsComAccuracyZeroOuNegativa() {
		assertThatThrownBy(() -> new LeituraGps.Capturada(-23.5, -46.6, 0.0))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new LeituraGps.Capturada(-23.5, -46.6, -1.0))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void deveAceitarEstadosDegradadosDeGps() {
		assertThat(new LeituraGps.Indisponivel()).isInstanceOf(LeituraGps.class);
		assertThat(new LeituraGps.Negada()).isInstanceOf(LeituraGps.class);
	}

	@Test
	void deveValidarReferenciaReservaExternaEUsoSetorial() {
		assertThat(new ReferenciaReserva.Externa("RES-2026-01").codigo()).isEqualTo("RES-2026-01");
		assertThat(new ReferenciaReserva.UsoSetorial(UUID.randomUUID())).isInstanceOf(ReferenciaReserva.UsoSetorial.class);
		assertThatThrownBy(() -> new ReferenciaReserva.Externa("   "))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ReferenciaReserva.Externa(null))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
