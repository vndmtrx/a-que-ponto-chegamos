package io.github.vndmtrx.frota.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;
import java.util.UUID;

public record VeiculoEstadoResponse(
		UUID veiculoId,
		String placa,
		String modelo,
		String setor,
		String status,
		boolean viagemAberta,
		int ultimoHodometroEfetivo,
		@JsonProperty("_links") Map<String, HateoasLinkDto> links
) {
}
