package io.github.vndmtrx.frota.infrastructure.messaging;

import java.util.UUID;

public interface DestinatarioAlertaPort {

	String GESTAO_FROTA_EMAIL = "gestao.frota@frota.local";

	String resolverEmailPorCondutorOuAutor(UUID condutorId, UUID autorId);
}
