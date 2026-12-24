package io.github.vndmtrx.frota.infrastructure;

import io.github.vndmtrx.frota.TestcontainersConfiguration;
import io.github.vndmtrx.frota.api.dto.AuthTokenResponse;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AlertaMailpitIntegrationTest {

	private static final UUID CONDUTOR_OK_ID = UUID.fromString("22222222-2222-4222-8222-222222222201");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Value("${frota.test.mailpit-http-port}")
	private int mailpitHttpPort;

	@Value("${spring.mail.host}")
	private String mailpitHost;

	private String login(String usuario) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"usuario\":\"" + usuario + "\",\"senha\":\"senha123\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return jsonMapper.readValue(res.getResponse().getContentAsString(), AuthTokenResponse.class).accessToken();
	}

	@Test
	void devePublicarAlertaNoRabbitMqEEnviarEmailRealParaMailpit() throws Exception {
		String gestaoToken = login("gestao.frota");
		String servidorToken = login("condutor.ok");

		MvcResult veiculoRes = mockMvc.perform(post("/api/v1/gestao/veiculos")
						.header("Authorization", "Bearer " + gestaoToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"placa":"MPT-9E09","modelo":"Fiat Toro","setor":"Logística"}
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		VeiculoGestaoResponse veiculo = jsonMapper.readValue(veiculoRes.getResponse().getContentAsString(), VeiculoGestaoResponse.class);

		// Saída inicial + segunda saída gerando FECHAMENTO_AUTOMATICO_VIAGEM para condutor.ok@frota.local
		mockMvc.perform(post("/api/v1/veiculos/" + veiculo.veiculoId() + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Centro","hodometro":500,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(CONDUTOR_OK_ID)))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/v1/veiculos/" + veiculo.veiculoId() + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Aeroporto","hodometro":560,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(CONDUTOR_OK_ID)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.autoFechamentoAplicado").value(true));

		// Aguarda entrega assíncrona RabbitMQ -> Mailpit
		HttpClient client = HttpClient.newHttpClient();
		String messagesUrl = "http://" + mailpitHost + ":" + mailpitHttpPort + "/api/v1/messages";
		boolean delivered = false;
		long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
		while (System.nanoTime() < deadline) {
			HttpResponse<String> resp = client.send(
					HttpRequest.newBuilder(URI.create(messagesUrl)).GET().build(),
					HttpResponse.BodyHandlers.ofString()
			);
			if (resp.statusCode() == 200) {
				JsonNode root = jsonMapper.readTree(resp.body());
				for (JsonNode msg : root.path("messages")) {
					String subject = msg.path("Subject").asString("");
					if (subject.contains("MPT-9E09")) {
						delivered = true;
						assertThat(msg.path("To").get(0).path("Address").asString()).isEqualTo("condutor.ok@frota.local");
						break;
					}
				}
			}
			if (delivered) {
				break;
			}
			Thread.sleep(200);
		}
		assertThat(delivered).isTrue();

		// Verifica notificado_em preenchido no banco
		Integer countNotified = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM alertas_auditoria WHERE veiculo_id = ? AND notificado_em IS NOT NULL",
				Integer.class,
				veiculo.veiculoId()
		);
		assertThat(countNotified).isNotNull().isGreaterThanOrEqualTo(1);
	}
}
