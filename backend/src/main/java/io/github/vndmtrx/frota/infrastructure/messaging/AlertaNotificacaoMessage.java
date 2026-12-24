package io.github.vndmtrx.frota.infrastructure.messaging;

import java.time.Instant;
import java.util.UUID;

public record AlertaNotificacaoMessage(
		UUID alertaId,
		UUID veiculoId,
		String placa,
		String tipoAlerta,
		String destinatarioEmail,
		String detalhe,
		Instant registradoEm
) {
}
