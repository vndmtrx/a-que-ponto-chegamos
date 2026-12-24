package io.github.vndmtrx.frota.domain;

import java.util.UUID;

public record AlertaAuditoria(TipoAlerta tipo, UUID eventoOrigemId, String detalhe) {

	public enum TipoAlerta {
		FECHAMENTO_AUTOMATICO_VIAGEM,
		DIVERGENCIA_HODOMETRO,
		DISCREPANCIA_ARITMETICA_ABASTECIMENTO,
		CNH_VENCIDA_EM_TRANSITO
	}
}
