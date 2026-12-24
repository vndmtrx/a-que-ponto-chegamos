package io.github.vndmtrx.frota.security;

import io.github.vndmtrx.frota.api.dto.DomainErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class RefreshTokenRedisService {

	private static final String PREFIX_TOKEN = "refresh:token:";
	private static final String PREFIX_FAMILY = "refresh:family:";
	private static final String PREFIX_REVOKED = "refresh:family:revoked:";

	private static final DefaultRedisScript<String> ROTATE_SCRIPT = new DefaultRedisScript<>("""
			local tokenKey = KEYS[1]
			local newTokenKey = KEYS[2]
			local tokenPrefix = ARGV[1]
			local familyPrefix = ARGV[2]
			local revokedPrefix = ARGV[3]
			local newToken = ARGV[4]
			local ttl = tonumber(ARGV[5])

			local raw = redis.call('GET', tokenKey)
			if not raw then
				return 'MISSING'
			end

			local data = cjson.decode(raw)
			local familyId = data['familyId']
			local familyKey = familyPrefix .. familyId
			local revokedKey = revokedPrefix .. familyId

			if redis.call('EXISTS', revokedKey) == 1 or data['used'] == true then
				redis.call('SET', revokedKey, '1', 'EX', ttl)
				local members = redis.call('SMEMBERS', familyKey)
				for _, t in ipairs(members) do
					redis.call('DEL', tokenPrefix .. t)
				end
				redis.call('DEL', familyKey)
				return 'REUSE'
			end

			data['used'] = true
			redis.call('SET', tokenKey, cjson.encode(data), 'EX', ttl)
			redis.call('SET', newTokenKey, raw, 'EX', ttl)
			redis.call('SADD', familyKey, newToken)
			redis.call('EXPIRE', familyKey, ttl)
			return 'OK:' .. raw
			""", String.class);

	private final StringRedisTemplate redisTemplate;
	private final JsonMapper jsonMapper;
	private final Duration refreshTtl;
	private final SecureRandom secureRandom = new SecureRandom();

	private record StoredRefreshToken(
			String familyId,
			UUID autorId,
			UUID condutorId,
			String usuario,
			String nome,
			String email,
			List<String> papeis,
			boolean used
	) {
		LdapUser toLdapUser() {
			return new LdapUser(autorId, condutorId, usuario, nome, email, papeis);
		}
	}

	public record RotatedToken(String refreshToken, LdapUser user) {
	}

	public RefreshTokenRedisService(
			StringRedisTemplate redisTemplate,
			JsonMapper jsonMapper,
			@Value("${frota.security.refresh-token-ttl-seconds:43200}") long refreshTokenTtlSeconds
	) {
		this.redisTemplate = redisTemplate;
		this.jsonMapper = jsonMapper;
		this.refreshTtl = Duration.ofSeconds(refreshTokenTtlSeconds);
	}

	public String issueInitialToken(LdapUser user) {
		String familyId = UUID.randomUUID().toString();
		return storeNewToken(familyId, user);
	}

	public RotatedToken rotate(String refreshToken) {
		String novoToken = generateOpaqueToken();
		String result = redisTemplate.execute(
				ROTATE_SCRIPT,
				List.of(tokenKey(refreshToken), tokenKey(novoToken)),
				PREFIX_TOKEN,
				PREFIX_FAMILY,
				PREFIX_REVOKED,
				novoToken,
				String.valueOf(refreshTtl.toSeconds())
		);

		if (result == null || "MISSING".equals(result)) {
			throw new AuthException(
					DomainErrorCode.TOKEN_EXPIRADO,
					401,
					"Refresh token expirado ou inválido. Faça login novamente."
			);
		}
		if ("REUSE".equals(result)) {
			throw new AuthException(
					DomainErrorCode.REFRESH_TOKEN_REUSE_DETECTED,
					401,
					"Reutilização de refresh token detectada. Por segurança, todas as sessões foram encerradas; faça login novamente."
			);
		}
		if (!result.startsWith("OK:")) {
			throw new IllegalStateException("Resposta inesperada do script de rotação de token: " + result);
		}

		StoredRefreshToken stored = jsonMapper.readValue(result.substring(3), StoredRefreshToken.class);
		return new RotatedToken(novoToken, stored.toLdapUser());
	}

	public void revokeByToken(String refreshToken) {
		if (refreshToken == null || refreshToken.isBlank()) {
			return;
		}
		String raw = redisTemplate.opsForValue().get(tokenKey(refreshToken));
		if (raw == null) {
			return;
		}
		StoredRefreshToken stored = jsonMapper.readValue(raw, StoredRefreshToken.class);
		revokeFamily(stored.familyId());
	}

	private String storeNewToken(String familyId, LdapUser user) {
		String token = generateOpaqueToken();
		StoredRefreshToken payload = new StoredRefreshToken(
				familyId,
				user.autorId(),
				user.condutorId(),
				user.usuario(),
				user.nome(),
				user.email(),
				user.papeis(),
				false
		);
		redisTemplate.opsForValue().set(tokenKey(token), jsonMapper.writeValueAsString(payload), refreshTtl);
		redisTemplate.opsForSet().add(familyKey(familyId), token);
		redisTemplate.expire(familyKey(familyId), refreshTtl);
		return token;
	}

	private void revokeFamily(String familyId) {
		redisTemplate.opsForValue().set(revokedKey(familyId), "1", refreshTtl);
		Set<String> tokens = redisTemplate.opsForSet().members(familyKey(familyId));
		if (tokens != null && !tokens.isEmpty()) {
			for (String token : tokens) {
				redisTemplate.delete(tokenKey(token));
			}
		}
		redisTemplate.delete(familyKey(familyId));
	}

	private String generateOpaqueToken() {
		byte[] bytes = new byte[32];
		secureRandom.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static String tokenKey(String token) {
		return PREFIX_TOKEN + token;
	}

	private static String familyKey(String familyId) {
		return PREFIX_FAMILY + familyId;
	}

	private static String revokedKey(String familyId) {
		return PREFIX_REVOKED + familyId;
	}
}
