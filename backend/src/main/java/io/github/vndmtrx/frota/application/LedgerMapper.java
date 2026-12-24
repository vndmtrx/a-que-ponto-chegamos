package io.github.vndmtrx.frota.application;

import io.github.vndmtrx.frota.domain.EventoLedger;
import io.github.vndmtrx.frota.domain.EventoLedger.AbastecimentoRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.ChegadaRegistrada;
import io.github.vndmtrx.frota.domain.EventoLedger.DivergenciaHodometroDetectada;
import io.github.vndmtrx.frota.domain.EventoLedger.EventoRetificado;
import io.github.vndmtrx.frota.domain.EventoLedger.OrigemChegada;
import io.github.vndmtrx.frota.domain.EventoLedger.PedagioRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.SaidaRegistrada;
import io.github.vndmtrx.frota.domain.Hodometro;
import io.github.vndmtrx.frota.domain.LeituraGps;
import io.github.vndmtrx.frota.domain.ReferenciaReserva;
import io.github.vndmtrx.frota.domain.ValorMonetarioAuditoria;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoEntity;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class LedgerMapper {

	private final JsonMapper jsonMapper;

	public LedgerMapper(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	public EventoLedger toDomain(LedgerEventoEntity entity, UUID setorIdFallback) {
		LeituraGps gps = parseGps(entity);
		return switch (entity.getTipoEvento()) {
			case "SAIDA" -> {
				ReferenciaReserva reserva = (entity.getReferenciaReserva() != null && !entity.getReferenciaReserva().isBlank())
						? new ReferenciaReserva.Externa(entity.getReferenciaReserva())
						: new ReferenciaReserva.UsoSetorial(setorIdFallback);
				yield new SaidaRegistrada(
						entity.getId(),
						entity.getVeiculoId(),
						entity.getAutorLancamentoId(),
						entity.getCondutorHabilitadoId(),
						new Hodometro(entity.getHodometro()),
						reserva,
						gps,
						entity.getRegistradoEm()
				);
			}
			case "CHEGADA" -> new ChegadaRegistrada(
					entity.getId(),
					entity.getVeiculoId(),
					entity.getAutorLancamentoId(),
					entity.getCondutorHabilitadoId(),
					new Hodometro(entity.getHodometro()),
					OrigemChegada.valueOf(entity.getOrigemChegada()),
					gps,
					entity.getRegistradoEm()
			);
			case "ABASTECIMENTO" -> new AbastecimentoRegistrado(
					entity.getId(),
					entity.getVeiculoId(),
					entity.getAutorLancamentoId(),
					new Hodometro(entity.getHodometro()),
					entity.getMililitros(),
					entity.getPrecoPorLitroCentavos(),
					new ValorMonetarioAuditoria(entity.getValorCentavos()),
					gps,
					entity.getRegistradoEm()
			);
			case "PEDAGIO" -> new PedagioRegistrado(
					entity.getId(),
					entity.getVeiculoId(),
					entity.getAutorLancamentoId(),
					new ValorMonetarioAuditoria(entity.getValorCentavos()),
					gps,
					entity.getRegistradoEm()
			);
			case "DIVERGENCIA_HODOMETRO" -> {
				Map<String, Object> payload = parsePayload(entity.getPayload());
				int hodometroAnterior = payload.get("hodometroAnterior") instanceof Number n ? n.intValue() : 0;
				yield new DivergenciaHodometroDetectada(
						entity.getId(),
						entity.getVeiculoId(),
						entity.getAutorLancamentoId(),
						entity.getEventoReferenciadoId(),
						entity.getEventoSecundarioId(),
						new Hodometro(hodometroAnterior),
						new Hodometro(entity.getHodometro()),
						entity.getRegistradoEm()
				);
			}
			case "RETIFICACAO" -> new EventoRetificado(
					entity.getId(),
					entity.getVeiculoId(),
					entity.getAutorLancamentoId(),
					entity.getEventoReferenciadoId(),
					new Hodometro(entity.getHodometro()),
					entity.getMotivoRetificacao(),
					entity.getRegistradoEm()
			);
			default -> throw new IllegalStateException("Tipo de evento desconhecido no banco: " + entity.getTipoEvento());
		};
	}

	public LedgerEventoEntity toEntity(
			EventoLedger evento,
			String idempotencyKey,
			String origemTrajeto,
			String destinoPrevisto,
			String observacao,
			String postoOuPraca
	) {
		Map<String, Object> payload = new LinkedHashMap<>();
		String tipo = switch (evento) {
			case SaidaRegistrada _ -> "SAIDA";
			case ChegadaRegistrada _ -> "CHEGADA";
			case AbastecimentoRegistrado _ -> "ABASTECIMENTO";
			case PedagioRegistrado _ -> "PEDAGIO";
			case DivergenciaHodometroDetectada _ -> "DIVERGENCIA_HODOMETRO";
			case EventoRetificado _ -> "RETIFICACAO";
		};

		switch (evento) {
			case SaidaRegistrada s -> {
				payload.put("condutorId", s.condutorId());
				payload.put("hodometro", s.hodometro().km());
				payload.put("origem", origemTrajeto);
				payload.put("destinoPrevisto", destinoPrevisto);
				if (s.referenciaReserva() instanceof ReferenciaReserva.Externa ext) {
					payload.put("modoReserva", "RESERVA_EXTERNA");
					payload.put("referenciaReserva", ext.codigo());
				} else if (s.referenciaReserva() instanceof ReferenciaReserva.UsoSetorial uso) {
					payload.put("modoReserva", "USO_SETORIAL");
					payload.put("setorId", uso.setorId());
				}
				putGpsPayload(payload, s.leituraGps());
			}
			case ChegadaRegistrada c -> {
				payload.put("condutorId", c.condutorId());
				payload.put("hodometro", c.hodometro().km());
				payload.put("origemChegada", c.origem().name());
				if (observacao != null) {
					payload.put("observacao", observacao);
				}
				putGpsPayload(payload, c.leituraGps());
			}
			case AbastecimentoRegistrado a -> {
				payload.put("hodometro", a.hodometro().km());
				payload.put("mililitros", a.mililitros());
				payload.put("precoPorLitroCentavos", a.precoPorLitroCentavos());
				payload.put("valorTotalCentavos", a.valorTotalInformado().centavos());
				if (postoOuPraca != null) {
					payload.put("posto", postoOuPraca);
				}
				putGpsPayload(payload, a.leituraGps());
			}
			case PedagioRegistrado p -> {
				payload.put("valorCentavos", p.valorPago().centavos());
				payload.put("praca", postoOuPraca);
				putGpsPayload(payload, p.leituraGps());
			}
			case DivergenciaHodometroDetectada d -> {
				payload.put("eventoAnteriorId", d.eventoAnteriorId());
				payload.put("eventoNovoId", d.eventoNovoId());
				payload.put("hodometroAnterior", d.hodometroAnterior().km());
				payload.put("hodometroInformado", d.hodometroInformado().km());
			}
			case EventoRetificado r -> {
				payload.put("eventoReferenciadoId", r.eventoReferenciadoId());
				payload.put("novoHodometroEfetivo", r.novoHodometroEfetivo().km());
				payload.put("motivo", r.motivo());
			}
		}

		String payloadJson = jsonMapper.writeValueAsString(payload);
		LedgerEventoEntity entity = LedgerEventoEntity.createBase(
				evento.id(),
				evento.veiculoId(),
				tipo,
				evento.autorLancamentoId(),
				payloadJson,
				idempotencyKey,
				evento.registradoEmServidor()
		);

		switch (evento) {
			case SaidaRegistrada s -> {
				entity.setCondutorHabilitadoId(s.condutorId());
				entity.setHodometro(s.hodometro().km());
				entity.setOrigemTrajeto(origemTrajeto);
				entity.setDestinoPrevisto(destinoPrevisto);
				if (s.referenciaReserva() instanceof ReferenciaReserva.Externa ext) {
					entity.setReferenciaReserva(ext.codigo());
				}
				applyGpsColumns(entity, s.leituraGps());
			}
			case ChegadaRegistrada c -> {
				entity.setCondutorHabilitadoId(c.condutorId());
				entity.setHodometro(c.hodometro().km());
				entity.setOrigemChegada(c.origem().name());
				entity.setObservacao(observacao);
				applyGpsColumns(entity, c.leituraGps());
			}
			case AbastecimentoRegistrado a -> {
				entity.setHodometro(a.hodometro().km());
				entity.setMililitros(a.mililitros());
				entity.setPrecoPorLitroCentavos(a.precoPorLitroCentavos());
				entity.setValorCentavos(a.valorTotalInformado().centavos());
				entity.setPostoOuPraca(postoOuPraca);
				applyGpsColumns(entity, a.leituraGps());
			}
			case PedagioRegistrado p -> {
				entity.setValorCentavos(p.valorPago().centavos());
				entity.setPostoOuPraca(postoOuPraca);
				applyGpsColumns(entity, p.leituraGps());
			}
			case DivergenciaHodometroDetectada d -> {
				entity.setEventoReferenciadoId(d.eventoAnteriorId());
				entity.setEventoSecundarioId(d.eventoNovoId());
				entity.setHodometro(d.hodometroInformado().km());
			}
			case EventoRetificado r -> {
				entity.setEventoReferenciadoId(r.eventoReferenciadoId());
				entity.setHodometro(r.novoHodometroEfetivo().km());
				entity.setMotivoRetificacao(r.motivo());
			}
		}
		return entity;
	}

	private LeituraGps parseGps(LedgerEventoEntity entity) {
		if (entity.getGpsStatus() == null) {
			return new LeituraGps.Indisponivel();
		}
		return switch (entity.getGpsStatus()) {
			case "CAPTURADA" -> new LeituraGps.Capturada(
					entity.getGpsLatitude(),
					entity.getGpsLongitude(),
					entity.getGpsAccuracyMetros()
			);
			case "NEGADA" -> new LeituraGps.Negada();
			default -> new LeituraGps.Indisponivel();
		};
	}

	private void applyGpsColumns(LedgerEventoEntity entity, LeituraGps gps) {
		switch (gps) {
			case LeituraGps.Capturada c -> {
				entity.setGpsStatus("CAPTURADA");
				entity.setGpsLatitude(c.latitude());
				entity.setGpsLongitude(c.longitude());
				entity.setGpsAccuracyMetros(c.accuracyMetros());
			}
			case LeituraGps.Indisponivel _ -> entity.setGpsStatus("INDISPONIVEL");
			case LeituraGps.Negada _ -> entity.setGpsStatus("NEGADA");
		}
	}

	private void putGpsPayload(Map<String, Object> payload, LeituraGps gps) {
		switch (gps) {
			case LeituraGps.Capturada c -> {
				payload.put("gpsStatus", "CAPTURADA");
				payload.put("gpsLatitude", c.latitude());
				payload.put("gpsLongitude", c.longitude());
				payload.put("gpsAccuracyMetros", c.accuracyMetros());
			}
			case LeituraGps.Indisponivel _ -> payload.put("gpsStatus", "INDISPONIVEL");
			case LeituraGps.Negada _ -> payload.put("gpsStatus", "NEGADA");
		}
	}

	private Map<String, Object> parsePayload(String json) {
		return jsonMapper.readValue(json, new TypeReference<>() {
		});
	}
}
