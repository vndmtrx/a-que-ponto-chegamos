package io.github.vndmtrx.frota.infrastructure.persistence;

import io.github.vndmtrx.frota.domain.CondutorHabilitado;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "condutores")
public class CondutorEntity {

	@Id
	private UUID id;

	@Column(nullable = false, length = 120)
	private String nome;

	@Column(name = "matricula_corporativa", nullable = false, unique = true, length = 64)
	private String matriculaCorporativa;

	@Column(nullable = false, length = 160)
	private String email;

	@Column(name = "validade_cnh", nullable = false)
	private LocalDate validadeCnh;

	@Column(nullable = false)
	private boolean habilitado;

	@Column(name = "criado_em", nullable = false, updatable = false)
	private Instant criadoEm;

	@Column(name = "atualizado_em", nullable = false)
	private Instant atualizadoEm;

	protected CondutorEntity() {
	}

	public CondutorEntity(
			UUID id,
			String nome,
			String matriculaCorporativa,
			String email,
			LocalDate validadeCnh,
			boolean habilitado,
			Instant agora
	) {
		this.id = id;
		this.nome = nome;
		this.matriculaCorporativa = matriculaCorporativa;
		this.email = email;
		this.validadeCnh = validadeCnh;
		this.habilitado = habilitado;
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

	public CondutorHabilitado toDomain() {
		return new CondutorHabilitado(id, nome, validadeCnh, habilitado);
	}

	public UUID getId() {
		return id;
	}

	public String getNome() {
		return nome;
	}

	public String getMatriculaCorporativa() {
		return matriculaCorporativa;
	}

	public String getEmail() {
		return email;
	}

	public LocalDate getValidadeCnh() {
		return validadeCnh;
	}

	public void setValidadeCnh(LocalDate validadeCnh) {
		this.validadeCnh = validadeCnh;
	}

	public boolean isHabilitado() {
		return habilitado;
	}

	public void setHabilitado(boolean habilitado) {
		this.habilitado = habilitado;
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
