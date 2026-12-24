package io.github.vndmtrx.frota.domain;

public record ValorMonetarioAuditoria(long centavos) {

	public static final long TOLERANCIA_ARITMETICA_CENTAVOS = 5L;

	public ValorMonetarioAuditoria {
		if (centavos < 0) {
			throw new IllegalArgumentException("Valor monetário não pode ser negativo: " + centavos);
		}
	}

	public long diferencaAbsolutaCentavos(ValorMonetarioAuditoria outro) {
		return Math.abs(this.centavos - outro.centavos);
	}

	public boolean excedeTolerancia(ValorMonetarioAuditoria esperado) {
		return diferencaAbsolutaCentavos(esperado) > TOLERANCIA_ARITMETICA_CENTAVOS;
	}
}
