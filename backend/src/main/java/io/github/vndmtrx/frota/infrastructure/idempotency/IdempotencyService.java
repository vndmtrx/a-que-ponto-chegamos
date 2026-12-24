package io.github.vndmtrx.frota.infrastructure.idempotency;

import io.github.vndmtrx.frota.domain.CodigoErroDominio;
import io.github.vndmtrx.frota.domain.OperacaoBloqueadaException;
import io.github.vndmtrx.frota.infrastructure.persistence.IdempotencyRegistroEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.IdempotencyRegistroJpaRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Service
public class IdempotencyService {

	private static final String REDIS_PREFIX = "idempotency:";
	private static final Duration REDIS_TTL = Duration.ofHours(24);

	public record IdempotencyHit(int httpStatus, String responseJson) {
	}

	private record CachedIdempotency(String assinaturaPayload, int httpStatus, String responseBody) {
	}

	private final StringRedisTemplate redisTemplate;
	private final IdempotencyRegistroJpaRepository repository;
	private final JsonMapper jsonMapper;

	public IdempotencyService(
			StringRedisTemplate redisTemplate,
			IdempotencyRegistroJpaRepository repository,
			JsonMapper jsonMapper
	) {
		this.redisTemplate = redisTemplate;
		this.repository = repository;
		this.jsonMapper = jsonMapper;
	}

	public void validateKey(String idempotencyKey) {
		if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
			throw new IllegalArgumentException("Header Idempotency-Key é obrigatório e deve ter entre 1 e 128 caracteres.");
		}
	}

	public String computeSignature(String operacao, UUID veiculoId, UUID autorId, Object dto) {
		String dtoJson = jsonMapper.writeValueAsString(dto);
		String raw = operacao + "|" + veiculoId + "|" + autorId + "|" + dtoJson;
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("Algoritmo SHA-256 indisponível", ex);
		}
	}

	public Optional<IdempotencyHit> checkExisting(String idempotencyKey, String assinaturaPayload) {
		String cachedRaw = safeRedisGet(REDIS_PREFIX + idempotencyKey);
		if (cachedRaw != null) {
			CachedIdempotency cached = jsonMapper.readValue(cachedRaw, CachedIdempotency.class);
			return Optional.of(verifyMatch(cached.assinaturaPayload(), cached.httpStatus(), cached.responseBody(), assinaturaPayload));
		}

		Optional<IdempotencyRegistroEntity> dbOpt = repository.findById(idempotencyKey);
		if (dbOpt.isPresent()) {
			IdempotencyRegistroEntity entity = dbOpt.get();
			cacheInRedis(idempotencyKey, entity.getAssinaturaPayload(), entity.getHttpStatus(), entity.getResponseBody());
			return Optional.of(verifyMatch(entity.getAssinaturaPayload(), entity.getHttpStatus(), entity.getResponseBody(), assinaturaPayload));
		}
		return Optional.empty();
	}

	public String saveResponse(
			String idempotencyKey,
			String operacao,
			UUID veiculoId,
			String assinaturaPayload,
			int httpStatus,
			Object responseDto,
			Instant agora
	) {
		String responseJson = jsonMapper.writeValueAsString(responseDto);
		IdempotencyRegistroEntity entity = new IdempotencyRegistroEntity(
				idempotencyKey,
				operacao,
				veiculoId,
				assinaturaPayload,
				httpStatus,
				responseJson,
				agora
		);
		repository.saveAndFlush(entity);
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					cacheInRedis(idempotencyKey, assinaturaPayload, httpStatus, responseJson);
				}
			});
		} else {
			cacheInRedis(idempotencyKey, assinaturaPayload, httpStatus, responseJson);
		}
		return responseJson;
	}

	public <T> T deserialize(String json, Class<T> type) {
		return jsonMapper.readValue(json, type);
	}

	private IdempotencyHit verifyMatch(
			String storedSignature,
			int httpStatus,
			String responseBody,
			String currentSignature
	) {
		if (!storedSignature.equals(currentSignature)) {
			throw new OperacaoBloqueadaException(
					CodigoErroDominio.IDEMPOTENCY_CONFLICT,
					"Mesma Idempotency-Key reutilizada com conteúdo diferente."
			);
		}
		return new IdempotencyHit(httpStatus, responseBody);
	}

	private String safeRedisGet(String key) {
		try {
			return redisTemplate.opsForValue().get(key);
		} catch (RuntimeException ex) {
			return null;
		}
	}

	private void cacheInRedis(String idempotencyKey, String assinaturaPayload, int httpStatus, String responseBody) {
		try {
			String cached = jsonMapper.writeValueAsString(new CachedIdempotency(assinaturaPayload, httpStatus, responseBody));
			redisTemplate.opsForValue().set(REDIS_PREFIX + idempotencyKey, cached, REDIS_TTL);
		} catch (RuntimeException ignored) {
			// Fallback para persistência PostgreSQL já garantida.
		}
	}
}
