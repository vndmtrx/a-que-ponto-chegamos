package io.github.vndmtrx.frota.domain;

import java.util.List;

public record ResultadoRegistro(
		List<EventoLedger> eventosGerados,
		List<AlertaAuditoria> alertasInternosAuditoria,
		boolean idempotenteReaproveitado
) {
}
