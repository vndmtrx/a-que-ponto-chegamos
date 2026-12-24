package io.github.vndmtrx.frota.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "veiculos")
public class VeiculoEntity {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 8)
	private String placa;

	@Column(nullable = false, length = 80)
	private String modelo;

	@Column(nullable = false, length = 80)
	private String setor;

	@Column(name = "setor_id", nullable = false)
	private UUID setorId;

	@Column(nullable = false, length = 16)
	private String status;

	@Column(name = "hodometro_inicial", nullable = false)
	private int hodometroInicial;

	@Column(name = "criado_em", nullable = false, updatable = false)
	private Instant criadoEm;

	@Column(name = "atualizado_em", nullable = false)
	private Instant atualizadoEm;

	protected VeiculoEntity() {
	}

	public VeiculoEntity(
			UUID id,
			String placa,
			String modelo,
			String setor,
			UUID setorId,
			String status,
			int hodometroInicial,
			Instant agora
	) {
		this.id = id;
		this.placa = placa;
		this.modelo = modelo;
		this.setor = setor;
		this.setorId = setorId;
		this.status = status;
		this.hodometroInicial = hodometroInicial;
		this.criadoEm = agora;
		this.atualizadoEm = agora;
	}

	@PrePersist
	void prePersist() {
		Instant now = Instant.now();
		if (criadoEm == null) {
			criadoEm = now;
		}
		if (atualizadoEm == null) {
			atualizadoEm = now;
		}
	}

	@PreUpdate
	void preUpdate() {
		atualizadoEm = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public String getPlaca() {
		return placa;
	}

	public void setPlaca(String placa) {
		this.placa = placa;
	}

	public String getModelo() {
		return modelo;
	}

	public String getSetor() {
		return setor;
	}

	public void setSetor(String setor) {
		this.setor = setor;
	}

	public UUID getSetorId() {
		return setorId;
	}

	public void setSetorId(UUID setorId) {
		this.setorId = setorId;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public int getHodometroInicial() {
		return hodometroInicial;
	}

	public boolean isAtivo() {
		return "ATIVO".equals(status);
	}

	public Instant getCriadoEm() {
		return criadoEm;
	}

	public Instant getAtualizadoEm() {
		return atualizadoEm;
	}

	public void setAtualizadoEm(Instant atualizadoEm) {
		this.atualizadoEm = atualizadoEm;
	}
}
