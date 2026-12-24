package io.github.vndmtrx.frota.api.dto;

import java.util.List;

public record AuditoriaEventoPage(
		List<EventoLedgerResumo> content,
		PageMeta meta
) {
}
