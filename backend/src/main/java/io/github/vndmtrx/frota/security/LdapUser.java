package io.github.vndmtrx.frota.security;

import java.util.List;
import java.util.UUID;

public record LdapUser(
		UUID autorId,
		UUID condutorId,
		String usuario,
		String nome,
		String email,
		List<String> papeis
) {
}
