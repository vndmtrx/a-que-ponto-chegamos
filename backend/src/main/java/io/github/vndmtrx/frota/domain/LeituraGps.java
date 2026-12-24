package io.github.vndmtrx.frota.domain;

public sealed interface LeituraGps {

	record Capturada(double latitude, double longitude, double accuracyMetros) implements LeituraGps {
		public Capturada {
			if (accuracyMetros <= 0) {
				throw new IllegalArgumentException("accuracyMetros deve ser maior que zero: " + accuracyMetros);
			}
		}
	}

	record Indisponivel() implements LeituraGps {
	}

	record Negada() implements LeituraGps {
	}
}
