package io.github.vndmtrx.frota.security;

import io.github.vndmtrx.frota.TestcontainersConfiguration;
import io.github.vndmtrx.frota.api.dto.AuthTokenResponse;
import io.github.vndmtrx.frota.infrastructure.MutableClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private MutableClock mutableClock;

	@Autowired
	private StubLdapAuthAdapter stubLdapAuthAdapter;

	@AfterEach
	void tearDown() {
		mutableClock.reset();
		stubLdapAuthAdapter.setDisponivel(true);
	}

	@Test
	void deveAutenticarRotacionarRefreshTokenEDetectarReuso() throws Exception {
		MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"usuario":"condutor.ok","senha":"senha123"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresInSeconds").value(900))
				.andExpect(jsonPath("$.papeis[0]").value("ROLE_SERVIDOR"))
				.andReturn();

		AuthTokenResponse tokens1 = jsonMapper.readValue(
				loginResult.getResponse().getContentAsString(),
				AuthTokenResponse.class
		);

		// Rotação legítima
		MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(new RefreshPayload(tokens1.refreshToken()))))
				.andExpect(status().isOk())
				.andReturn();

		AuthTokenResponse tokens2 = jsonMapper.readValue(
				refreshResult.getResponse().getContentAsString(),
				AuthTokenResponse.class
		);
		assertThat(tokens2.refreshToken()).isNotEqualTo(tokens1.refreshToken());

		// Reapresentação do token antigo -> REFRESH_TOKEN_REUSE_DETECTED (401 problem+json)
		mockMvc.perform(post("/api/v1/auth/refresh")
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(new RefreshPayload(tokens1.refreshToken()))))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string("Content-Type", containsString("application/problem+json")))
				.andExpect(jsonPath("$.errorCode").value("REFRESH_TOKEN_REUSE_DETECTED"));

		// Toda a família foi revogada: o tokens2 também não funciona mais
		mockMvc.perform(post("/api/v1/auth/refresh")
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(new RefreshPayload(tokens2.refreshToken()))))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void deveRejeitarJwtExpiradoERevogarNoLogout() throws Exception {
		MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"usuario":"gestao.frota","senha":"senha123"}
								"""))
				.andExpect(status().isOk())
				.andReturn();

		AuthTokenResponse tokens = jsonMapper.readValue(
				loginResult.getResponse().getContentAsString(),
				AuthTokenResponse.class
		);

		// Logout revoga família
		mockMvc.perform(post("/api/v1/auth/logout")
						.header("Authorization", "Bearer " + tokens.accessToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(new RefreshPayload(tokens.refreshToken()))))
				.andExpect(status().isNoContent());

		mockMvc.perform(post("/api/v1/auth/refresh")
						.contentType(MediaType.APPLICATION_JSON)
						.content(jsonMapper.writeValueAsString(new RefreshPayload(tokens.refreshToken()))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.errorCode").value("TOKEN_EXPIRADO"));

		// Avança relógio além de 15 minutos -> access token expirado
		mutableClock.advanceBy(Duration.ofMinutes(16));
		mockMvc.perform(get("/api/v1/veiculos/550e8400-e29b-41d4-a716-446655440000")
						.header("Authorization", "Bearer " + tokens.accessToken()))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string("Content-Type", containsString("application/problem+json")))
				.andExpect(jsonPath("$.errorCode").value("TOKEN_EXPIRADO"));
	}

	@Test
	void deveRetornar401CredenciaisInvalidasE503LdapIndisponivelECors() throws Exception {
		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"usuario":"condutor.ok","senha":"errada"}
								"""))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string("Content-Type", containsString("application/problem+json")))
				.andExpect(jsonPath("$.errorCode").value("CREDENCIAIS_INVALIDAS"));

		stubLdapAuthAdapter.setDisponivel(false);
		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"usuario":"condutor.ok","senha":"senha123"}
								"""))
				.andExpect(status().isServiceUnavailable())
				.andExpect(header().string("Content-Type", containsString("application/problem+json")))
				.andExpect(jsonPath("$.errorCode").value("LDAP_INDISPONIVEL"));

		mockMvc.perform(options("/api/v1/gestao/auditoria/eventos/export")
						.header("Origin", "http://localhost:5173")
						.header("Access-Control-Request-Method", "GET")
						.header("Access-Control-Request-Headers", "Authorization,Idempotency-Key"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
				.andExpect(header().string("Access-Control-Expose-Headers", containsString("Content-Disposition")));
	}

	private record RefreshPayload(String refreshToken) {
	}
}
