package io.github.vndmtrx.frota.api.dto;

import java.util.List;

public record AuthTokenResponse(
		String accessToken,
		String tokenType,
		long expiresInSeconds,
		String refreshToken,
		List<String> papeis
) {
}
