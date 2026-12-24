package io.github.vndmtrx.frota.security;

import java.util.List;
import java.util.UUID;

public record AuthenticatedUser(
		UUID autorId,
		UUID condutorId,
		String usuario,
		String nome,
		String email,
		List<String> papeis
) {
	public boolean hasRole(String role) {
		return papeis != null && papeis.contains(role);
	}

	public String primaryRole() {
		if (hasRole("ROLE_GESTAO_FROTA")) {
			return "ROLE_GESTAO_FROTA";
		}
		return papeis != null && !papeis.isEmpty() ? papeis.getFirst() : "ROLE_SERVIDOR";
	}
}
