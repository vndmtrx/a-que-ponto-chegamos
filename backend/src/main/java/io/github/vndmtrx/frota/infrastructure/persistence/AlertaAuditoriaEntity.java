package io.github.vndmtrx.frota.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "alertas_auditoria")
public class AlertaAuditoriaEntity {

	@Id
	private UUID id;

	@Column(name = "veiculo_id", nullable = false)
	private UUID veiculoId;

	@Column(name = "evento_origem_id", nullable = false)
	private UUID eventoOrigemId;

	@Column(name = "evento_alvo_id")
	private UUID eventoAlvoId;

	@Column(name = "destinatario_email", nullable = false, length = 160)
	private String destinatarioEmail;

	@Column(name = "tipo_alerta", nullable = false, length = 64)
	private String tipoAlerta;

	@Column(nullable = false)
	private String detalhe;

	@Column(nullable = false)
	private boolean resolvido;

	@Column(name = "resolvido_por_evento_id")
	private UUID resolvidoPorEventoId;

	@Column(name = "resolvido_em")
	private Instant resolvidoEm;

	@Column(name = "notificado_em")
	private Instant notificadoEm;

	@Column(name = "criado_em", nullable = false, updatable = false)
	private Instant criadoEm;

	protected AlertaAuditoriaEntity() {
	}

	public AlertaAuditoriaEntity(
			UUID id,
			UUID veiculoId,
			UUID eventoOrigemId,
			UUID eventoAlvoId,
			String destinatarioEmail,
			String tipoAlerta,
			String detalhe,
			Instant criadoEm
	) {
		this.id = id;
		this.veiculoId = veiculoId;
		this.eventoOrigemId = eventoOrigemId;
		this.eventoAlvoId = eventoAlvoId;
		this.destinatarioEmail = destinatarioEmail;
		this.tipoAlerta = tipoAlerta;
		this.detalhe = detalhe;
		this.resolvido = false;
		this.criadoEm = criadoEm;
	}

	@PrePersist
	void prePersist() {
		if (criadoEm == null) {
			criadoEm = Instant.now();
		}
	}

	public UUID getId() {
		return id;
	}

	public UUID getVeiculoId() {
		return veiculoId;
	}

	public UUID getEventoOrigemId() {
		return eventoOrigemId;
	}

	public UUID getEventoAlvoId() {
		return eventoAlvoId;
	}

	public String getDestinatarioEmail() {
		return destinatarioEmail;
	}

	public String getTipoAlerta() {
		return tipoAlerta;
	}

	public String getDetalhe() {
		return detalhe;
	}

	public boolean isResolvido() {
		return resolvido;
	}

	public void marcarResolvido(UUID resolvidoPorEventoId, Instant resolvidoEm) {
		this.resolvido = true;
		this.resolvidoPorEventoId = resolvidoPorEventoId;
		this.resolvidoEm = resolvidoEm;
	}

	public UUID getResolvidoPorEventoId() {
		return resolvidoPorEventoId;
	}

	public Instant getResolvidoEm() {
		return resolvidoEm;
	}

	public Instant getNotificadoEm() {
		return notificadoEm;
	}

	public void setNotificadoEm(Instant notificadoEm) {
		this.notificadoEm = notificadoEm;
	}

	public Instant getCriadoEm() {
		return criadoEm;
	}
}
