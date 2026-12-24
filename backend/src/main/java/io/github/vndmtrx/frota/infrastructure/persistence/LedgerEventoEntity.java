package io.github.vndmtrx.frota.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ledger_eventos")
public class LedgerEventoEntity {

	@Generated(event = EventType.INSERT)
	@Column(nullable = false, insertable = false, updatable = false)
	private Long seq;

	@Id
	private UUID id;

	@Column(name = "veiculo_id", nullable = false)
	private UUID veiculoId;

	@Column(name = "tipo_evento", nullable = false, length = 32)
	private String tipoEvento;

	@Column(name = "autor_lancamento_id", nullable = false)
	private UUID autorLancamentoId;

	@Column(name = "condutor_habilitado_id")
	private UUID condutorHabilitadoId;

	@Column
	private Integer hodometro;

	@Column(name = "origem_chegada", length = 32)
	private String origemChegada;

	@Column(name = "referencia_reserva", length = 64)
	private String referenciaReserva;

	@Column(name = "origem_trajeto", length = 120)
	private String origemTrajeto;

	@Column(name = "destino_previsto", length = 120)
	private String destinoPrevisto;

	@Column(length = 255)
	private String observacao;

	@Column
	private Long mililitros;

	@Column(name = "preco_por_litro_centavos")
	private Long precoPorLitroCentavos;

	@Column(name = "valor_centavos")
	private Long valorCentavos;

	@Column(name = "posto_ou_praca", length = 120)
	private String postoOuPraca;

	@Column(name = "evento_referenciado_id")
	private UUID eventoReferenciadoId;

	@Column(name = "evento_secundario_id")
	private UUID eventoSecundarioId;

	@Column(name = "motivo_retificacao", length = 300)
	private String motivoRetificacao;

	@Column(name = "gps_status", length = 16)
	private String gpsStatus;

	@Column(name = "gps_latitude")
	private Double gpsLatitude;

	@Column(name = "gps_longitude")
	private Double gpsLongitude;

	@Column(name = "gps_accuracy_metros")
	private Double gpsAccuracyMetros;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private String payload;

	@Column(name = "idempotency_key", unique = true, length = 128)
	private String idempotencyKey;

	@Column(name = "registrado_em", nullable = false)
	private Instant registradoEm;

	protected LedgerEventoEntity() {
	}

	public static LedgerEventoEntity createBase(
			UUID id,
			UUID veiculoId,
			String tipoEvento,
			UUID autorLancamentoId,
			String payloadJson,
			String idempotencyKey,
			Instant registradoEm
	) {
		LedgerEventoEntity entity = new LedgerEventoEntity();
		entity.id = id;
		entity.veiculoId = veiculoId;
		entity.tipoEvento = tipoEvento;
		entity.autorLancamentoId = autorLancamentoId;
		entity.payload = payloadJson;
		entity.idempotencyKey = idempotencyKey;
		entity.registradoEm = registradoEm;
		return entity;
	}

	public Long getSeq() {
		return seq;
	}

	public UUID getId() {
		return id;
	}

	public UUID getVeiculoId() {
		return veiculoId;
	}

	public String getTipoEvento() {
		return tipoEvento;
	}

	public UUID getAutorLancamentoId() {
		return autorLancamentoId;
	}

	public UUID getCondutorHabilitadoId() {
		return condutorHabilitadoId;
	}

	public void setCondutorHabilitadoId(UUID condutorHabilitadoId) {
		this.condutorHabilitadoId = condutorHabilitadoId;
	}

	public Integer getHodometro() {
		return hodometro;
	}

	public void setHodometro(Integer hodometro) {
		this.hodometro = hodometro;
	}

	public String getOrigemChegada() {
		return origemChegada;
	}

	public void setOrigemChegada(String origemChegada) {
		this.origemChegada = origemChegada;
	}

	public String getReferenciaReserva() {
		return referenciaReserva;
	}

	public void setReferenciaReserva(String referenciaReserva) {
		this.referenciaReserva = referenciaReserva;
	}

	public String getOrigemTrajeto() {
		return origemTrajeto;
	}

	public void setOrigemTrajeto(String origemTrajeto) {
		this.origemTrajeto = origemTrajeto;
	}

	public String getDestinoPrevisto() {
		return destinoPrevisto;
	}

	public void setDestinoPrevisto(String destinoPrevisto) {
		this.destinoPrevisto = destinoPrevisto;
	}

	public String getObservacao() {
		return observacao;
	}

	public void setObservacao(String observacao) {
		this.observacao = observacao;
	}

	public Long getMililitros() {
		return mililitros;
	}

	public void setMililitros(Long mililitros) {
		this.mililitros = mililitros;
	}

	public Long getPrecoPorLitroCentavos() {
		return precoPorLitroCentavos;
	}

	public void setPrecoPorLitroCentavos(Long precoPorLitroCentavos) {
		this.precoPorLitroCentavos = precoPorLitroCentavos;
	}

	public Long getValorCentavos() {
		return valorCentavos;
	}

	public void setValorCentavos(Long valorCentavos) {
		this.valorCentavos = valorCentavos;
	}

	public String getPostoOuPraca() {
		return postoOuPraca;
	}

	public void setPostoOuPraca(String postoOuPraca) {
		this.postoOuPraca = postoOuPraca;
	}

	public UUID getEventoReferenciadoId() {
		return eventoReferenciadoId;
	}

	public void setEventoReferenciadoId(UUID eventoReferenciadoId) {
		this.eventoReferenciadoId = eventoReferenciadoId;
	}

	public UUID getEventoSecundarioId() {
		return eventoSecundarioId;
	}

	public void setEventoSecundarioId(UUID eventoSecundarioId) {
		this.eventoSecundarioId = eventoSecundarioId;
	}

	public String getMotivoRetificacao() {
		return motivoRetificacao;
	}

	public void setMotivoRetificacao(String motivoRetificacao) {
		this.motivoRetificacao = motivoRetificacao;
	}

	public String getGpsStatus() {
		return gpsStatus;
	}

	public void setGpsStatus(String gpsStatus) {
		this.gpsStatus = gpsStatus;
	}

	public Double getGpsLatitude() {
		return gpsLatitude;
	}

	public void setGpsLatitude(Double gpsLatitude) {
		this.gpsLatitude = gpsLatitude;
	}

	public Double getGpsLongitude() {
		return gpsLongitude;
	}

	public void setGpsLongitude(Double gpsLongitude) {
		this.gpsLongitude = gpsLongitude;
	}

	public Double getGpsAccuracyMetros() {
		return gpsAccuracyMetros;
	}

	public void setGpsAccuracyMetros(Double gpsAccuracyMetros) {
		this.gpsAccuracyMetros = gpsAccuracyMetros;
	}

	public String getPayload() {
		return payload;
	}

	public String getIdempotencyKey() {
		return idempotencyKey;
	}

	public Instant getRegistradoEm() {
		return registradoEm;
	}
}
