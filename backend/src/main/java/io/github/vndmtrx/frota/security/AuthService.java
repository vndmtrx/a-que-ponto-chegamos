package io.github.vndmtrx.frota.security;

import io.github.vndmtrx.frota.api.dto.AuthTokenResponse;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

	private final LdapAuthPort ldapAuthPort;
	private final JwtTokenService jwtTokenService;
	private final RefreshTokenRedisService refreshTokenRedisService;

	public AuthService(
			LdapAuthPort ldapAuthPort,
			JwtTokenService jwtTokenService,
			RefreshTokenRedisService refreshTokenRedisService
	) {
		this.ldapAuthPort = ldapAuthPort;
		this.jwtTokenService = jwtTokenService;
		this.refreshTokenRedisService = refreshTokenRedisService;
	}

	public AuthTokenResponse login(String usuario, String senha) {
		LdapUser user = ldapAuthPort.authenticate(usuario, senha);
		String accessToken = jwtTokenService.generateAccessToken(user);
		String refreshToken = refreshTokenRedisService.issueInitialToken(user);
		return new AuthTokenResponse(
				accessToken,
				"Bearer",
				jwtTokenService.getAccessTokenTtlSeconds(),
				refreshToken,
				user.papeis()
		);
	}

	public AuthTokenResponse refresh(String refreshToken) {
		RefreshTokenRedisService.RotatedToken rotated = refreshTokenRedisService.rotate(refreshToken);
		String accessToken = jwtTokenService.generateAccessToken(rotated.user());
		return new AuthTokenResponse(
				accessToken,
				"Bearer",
				jwtTokenService.getAccessTokenTtlSeconds(),
				rotated.refreshToken(),
				rotated.user().papeis()
		);
	}

	public void logout(String refreshToken) {
		refreshTokenRedisService.revokeByToken(refreshToken);
	}
}
