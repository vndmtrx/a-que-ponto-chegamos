package io.github.vndmtrx.frota.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "idempotency_registros")
public class IdempotencyRegistroEntity {

	@Id
	@Column(name = "idempotency_key", length = 128)
	private String idempotencyKey;

	@Column(nullable = false, length = 32)
	private String operacao;

	@Column(name = "veiculo_id", nullable = false)
	private UUID veiculoId;

	@Column(name = "assinatura_payload", nullable = false)
	private String assinaturaPayload;

	@Column(name = "http_status", nullable = false)
	private int httpStatus;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "response_body", nullable = false, columnDefinition = "jsonb")
	private String responseBody;

	@Column(name = "criado_em", nullable = false, updatable = false)
	private Instant criadoEm;

	protected IdempotencyRegistroEntity() {
	}

	public IdempotencyRegistroEntity(
			String idempotencyKey,
			String operacao,
			UUID veiculoId,
			String assinaturaPayload,
			int httpStatus,
			String responseBody,
			Instant criadoEm
	) {
		this.idempotencyKey = idempotencyKey;
		this.operacao = operacao;
		this.veiculoId = veiculoId;
		this.assinaturaPayload = assinaturaPayload;
		this.httpStatus = httpStatus;
		this.responseBody = responseBody;
		this.criadoEm = criadoEm;
	}

	@PrePersist
	void prePersist() {
		if (criadoEm == null) {
			criadoEm = Instant.now();
		}
	}

	public String getIdempotencyKey() {
		return idempotencyKey;
	}

	public String getOperacao() {
		return operacao;
	}

	public UUID getVeiculoId() {
		return veiculoId;
	}

	public String getAssinaturaPayload() {
		return assinaturaPayload;
	}

	public int getHttpStatus() {
		return httpStatus;
	}

	public String getResponseBody() {
		return responseBody;
	}

	public Instant getCriadoEm() {
		return criadoEm;
	}
}
