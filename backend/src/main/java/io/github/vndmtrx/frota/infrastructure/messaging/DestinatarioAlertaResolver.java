package io.github.vndmtrx.frota.infrastructure.messaging;

import io.github.vndmtrx.frota.infrastructure.persistence.CondutorEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorJpaRepository;
import io.github.vndmtrx.frota.security.LdapAuthPort;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class DestinatarioAlertaResolver implements DestinatarioAlertaPort {

	private final CondutorJpaRepository condutorRepository;
	private final LdapAuthPort ldapAuthPort;

	public DestinatarioAlertaResolver(CondutorJpaRepository condutorRepository, LdapAuthPort ldapAuthPort) {
		this.condutorRepository = condutorRepository;
		this.ldapAuthPort = ldapAuthPort;
	}

	@Override
	public String resolverEmailPorCondutorOuAutor(UUID condutorId, UUID autorId) {
		if (condutorId != null) {
			Optional<String> emailCondutor = condutorRepository.findById(condutorId)
					.map(CondutorEntity::getEmail)
					.filter(email -> !email.isBlank());
			if (emailCondutor.isPresent()) {
				return emailCondutor.get();
			}
		}
		if (autorId != null) {
			Optional<String> emailAutor = ldapAuthPort.findEmailByAutorId(autorId)
					.filter(email -> !email.isBlank());
			if (emailAutor.isPresent()) {
				return emailAutor.get();
			}
		}
		return GESTAO_FROTA_EMAIL;
	}
}
