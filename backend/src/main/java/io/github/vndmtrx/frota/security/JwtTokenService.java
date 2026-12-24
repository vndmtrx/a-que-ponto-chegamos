package io.github.vndmtrx.frota.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.vndmtrx.frota.api.dto.DomainErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class JwtTokenService {

	private final JwtEncoder jwtEncoder;
	private final JwtDecoder jwtDecoder;
	private final Clock clock;
	private final long accessTokenTtlSeconds;

	public JwtTokenService(
			@Value("${frota.security.jwt-secret}") String secret,
			@Value("${frota.security.access-token-ttl-seconds:900}") long accessTokenTtlSeconds,
			Clock clock
	) {
		byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
		if (keyBytes.length < 32) {
			throw new IllegalStateException("frota.security.jwt-secret deve possuir ao menos 32 bytes");
		}
		SecretKey secretKey = new SecretKeySpec(keyBytes, "HmacSHA256");
		this.jwtEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
		decoder.setJwtValidator(jwt -> {
			Instant exp = jwt.getExpiresAt();
			if (exp == null || !exp.isAfter(clock.instant())) {
				return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Access token expirado", null));
			}
			return OAuth2TokenValidatorResult.success();
		});
		this.jwtDecoder = decoder;
		this.clock = clock;
		this.accessTokenTtlSeconds = accessTokenTtlSeconds;
	}

	public String generateAccessToken(LdapUser user) {
		Instant now = clock.instant();
		Instant exp = now.plusSeconds(accessTokenTtlSeconds);
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.subject(user.usuario())
				.issuedAt(now)
				.expiresAt(exp)
				.id(UUID.randomUUID().toString())
				.claim("autorId", user.autorId().toString())
				.claim("condutorId", user.condutorId().toString())
				.claim("nome", user.nome())
				.claim("email", user.email())
				.claim("papeis", user.papeis())
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

	public AuthenticatedUser parseAndValidate(String token) {
		try {
			Jwt jwt = jwtDecoder.decode(token);
			UUID autorId = UUID.fromString(jwt.getClaimAsString("autorId"));
			UUID condutorId = UUID.fromString(jwt.getClaimAsString("condutorId"));
			String nome = jwt.getClaimAsString("nome");
			String email = jwt.getClaimAsString("email");
			List<String> papeis = jwt.getClaimAsStringList("papeis");
			return new AuthenticatedUser(
					autorId,
					condutorId,
					jwt.getSubject(),
					nome,
					email,
					papeis != null ? papeis : List.of()
			);
		} catch (JwtException ex) {
			String msg = ex.getMessage() != null && ex.getMessage().toLowerCase().contains("expir")
					? "Sessão expirada. Realize novo login ou atualize seu token."
					: "Token de acesso inválido.";
			DomainErrorCode code = ex.getMessage() != null && ex.getMessage().toLowerCase().contains("expir")
					? DomainErrorCode.TOKEN_EXPIRADO
					: DomainErrorCode.CREDENCIAIS_INVALIDAS;
			throw new AuthException(code, 401, msg);
		} catch (IllegalArgumentException ex) {
			throw new AuthException(DomainErrorCode.CREDENCIAIS_INVALIDAS, 401, "Token de acesso inválido.");
		}
	}

	public long getAccessTokenTtlSeconds() {
		return accessTokenTtlSeconds;
	}
}
