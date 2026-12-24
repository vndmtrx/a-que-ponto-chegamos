package io.github.vndmtrx.frota.security;

import java.util.Optional;
import java.util.UUID;

public interface LdapAuthPort {

	LdapUser authenticate(String usuario, String senha);

	Optional<String> findEmailByAutorId(UUID autorId);
}
