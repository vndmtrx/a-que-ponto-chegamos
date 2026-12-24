package io.github.vndmtrx.frota.domain;

public record Hodometro(int km) {

	public Hodometro {
		if (km < 0) {
			throw new IllegalArgumentException("Hodômetro não pode ser negativo: " + km);
		}
	}

	public boolean ehMenorQue(Hodometro outro) {
		return this.km < outro.km;
	}
}
