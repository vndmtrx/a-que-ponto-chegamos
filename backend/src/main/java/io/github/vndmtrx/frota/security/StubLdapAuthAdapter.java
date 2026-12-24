package io.github.vndmtrx.frota.security;

import io.github.vndmtrx.frota.api.dto.DomainErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class StubLdapAuthAdapter implements LdapAuthPort {

	private record DemoCredential(LdapUser user, String password) {
	}

	private static final Map<String, DemoCredential> USUARIOS = Map.of(
			"condutor.ok", new DemoCredential(
					new LdapUser(
							UUID.fromString("11111111-1111-4111-8111-111111111101"),
							UUID.fromString("22222222-2222-4222-8222-222222222201"),
							"condutor.ok",
							"Maria Silva",
							"condutor.ok@frota.local",
							List.of("ROLE_SERVIDOR")
					),
					"senha123"
			),
			"condutor.vencido", new DemoCredential(
					new LdapUser(
							UUID.fromString("11111111-1111-4111-8111-111111111102"),
							UUID.fromString("22222222-2222-4222-8222-222222222202"),
							"condutor.vencido",
							"Roberto Lima",
							"condutor.vencido@frota.local",
							List.of("ROLE_SERVIDOR")
					),
					"senha123"
			),
			"gestao.frota", new DemoCredential(
					new LdapUser(
							UUID.fromString("11111111-1111-4111-8111-111111111103"),
							UUID.fromString("22222222-2222-4222-8222-222222222203"),
							"gestao.frota",
							"Ana Gestora",
							"gestao.frota@frota.local",
							List.of("ROLE_GESTAO_FROTA")
					),
					"senha123"
			)
	);

	private volatile boolean disponivel;

	public StubLdapAuthAdapter(@Value("${frota.security.ldap-disponivel:true}") boolean disponivel) {
		this.disponivel = disponivel;
	}

	public void setDisponivel(boolean disponivel) {
		this.disponivel = disponivel;
	}

	public boolean isDisponivel() {
		return disponivel;
	}

	@Override
	public LdapUser authenticate(String usuario, String senha) {
		if (!disponivel) {
			throw new AuthException(
					DomainErrorCode.LDAP_INDISPONIVEL,
					503,
					"Diretório corporativo temporariamente indisponível. Tente novamente em instantes ou acione o Setor de Gestão da Frota."
			);
		}
		if (usuario == null || senha == null) {
			throw credenciaisInvalidas();
		}
		DemoCredential cred = USUARIOS.get(usuario.trim());
		if (cred == null || !cred.password().equals(senha)) {
			throw credenciaisInvalidas();
		}
		return cred.user();
	}

	@Override
	public Optional<String> findEmailByAutorId(UUID autorId) {
		if (autorId == null) {
			return Optional.empty();
		}
		return USUARIOS.values().stream()
				.map(DemoCredential::user)
				.filter(u -> autorId.equals(u.autorId()))
				.map(LdapUser::email)
				.findFirst();
	}

	private AuthException credenciaisInvalidas() {
		return new AuthException(
				DomainErrorCode.CREDENCIAIS_INVALIDAS,
				401,
				"Usuário ou senha inválidos. Confira suas credenciais institucionais."
		);
	}
}
