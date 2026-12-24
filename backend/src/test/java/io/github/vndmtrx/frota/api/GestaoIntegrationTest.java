package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.TestcontainersConfiguration;
import io.github.vndmtrx.frota.api.dto.AuditoriaEventoPage;
import io.github.vndmtrx.frota.api.dto.AuthTokenResponse;
import io.github.vndmtrx.frota.api.dto.SaidaRegistradaResponse;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class GestaoIntegrationTest {

	private static final UUID CONDUTOR_OK_ID = UUID.fromString("22222222-2222-4222-8222-222222222201");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	private String login(String usuario) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"usuario\":\"" + usuario + "\",\"senha\":\"senha123\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return jsonMapper.readValue(res.getResponse().getContentAsString(), AuthTokenResponse.class).accessToken();
	}

	@Test
	void deveBloquearServidorCom403PermitirRetificacaoEExportarCsvSemDivergenciaInterna() throws Exception {
		String servidorToken = login("condutor.ok");
		String gestaoToken = login("gestao.frota");

		// Servidor comum recebe 403 em /api/v1/gestao/**
		mockMvc.perform(get("/api/v1/gestao/veiculos")
						.header("Authorization", "Bearer " + servidorToken))
				.andExpect(status().isForbidden())
				.andExpect(header().string("Content-Type", containsString("application/problem+json")))
				.andExpect(jsonPath("$.errorCode").value("RETIFICACAO_NAO_AUTORIZADA"));

		// Cadastra veículo e atualiza mantendo UUID
		MvcResult createRes = mockMvc.perform(post("/api/v1/gestao/veiculos")
						.header("Authorization", "Bearer " + gestaoToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"placa":"GST-4C04","modelo":"VW Saveiro","setor":"Unidade Norte"}
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		VeiculoGestaoResponse veiculo = jsonMapper.readValue(createRes.getResponse().getContentAsString(), VeiculoGestaoResponse.class);
		assertThat(veiculo.qrCodeUrl()).isEqualTo("/v/" + veiculo.veiculoId());

		mockMvc.perform(patch("/api/v1/gestao/veiculos/" + veiculo.veiculoId())
						.header("Authorization", "Bearer " + gestaoToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"setor":"Unidade Oeste"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.veiculoId").value(veiculo.veiculoId().toString()))
				.andExpect(jsonPath("$.setor").value("Unidade Oeste"));

		// Saída 1 com 150000 km -> Saída 2 com 15120 km (gera DIVERGENCIA_HODOMETRO)
		MvcResult s1Res = mockMvc.perform(post("/api/v1/veiculos/" + veiculo.veiculoId() + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","origem":"Garagem","destinoPrevisto":"Posto","hodometro":150000,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(CONDUTOR_OK_ID)))
				.andExpect(status().isCreated())
				.andReturn();
		SaidaRegistradaResponse s1 = jsonMapper.readValue(s1Res.getResponse().getContentAsString(), SaidaRegistradaResponse.class);

		mockMvc.perform(post("/api/v1/veiculos/" + veiculo.veiculoId() + "/saidas")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"condutorHabilitadoId":"%s","origem":"Posto","destinoPrevisto":"Sede","hodometro":15120,"telemetriaGps":{"status":"INDISPONIVEL"}}
								""".formatted(CONDUTOR_OK_ID)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.divergenciaHodometroDetectada").value(true));

		// Auditoria exclui linhas internas DIVERGENCIA_HODOMETRO e sinaliza divergenciaPendente=true
		MvcResult audRes = mockMvc.perform(get("/api/v1/gestao/auditoria/eventos")
						.header("Authorization", "Bearer " + gestaoToken)
						.param("veiculoId", veiculo.veiculoId().toString())
						.param("apenasDivergenciasPendentes", "true"))
				.andExpect(status().isOk())
				.andReturn();
		AuditoriaEventoPage audPage = jsonMapper.readValue(audRes.getResponse().getContentAsString(), AuditoriaEventoPage.class);
		assertThat(audPage.content()).isNotEmpty();
		assertThat(audPage.content()).allSatisfy(ev -> {
			assertThat(ev.tipoEvento().name()).isNotEqualTo("DIVERGENCIA_HODOMETRO");
			assertThat(ev.divergenciaPendente()).isTrue();
			assertThat(ev.detalheAuditoria()).isNotBlank();
		});

		// Servidor comum tentando retificar recebe 403
		mockMvc.perform(post("/api/v1/gestao/eventos/" + s1.eventoId() + "/retificacoes")
						.header("Authorization", "Bearer " + servidorToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"motivo":"Tentativa não autorizada","novoHodometro":15000}
								"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorCode").value("RETIFICACAO_NAO_AUTORIZADA"));

		// Gestão retifica evento original -> resolve divergência e atualiza hodômetro efetivo
		mockMvc.perform(post("/api/v1/gestao/eventos/" + s1.eventoId() + "/retificacoes")
						.header("Authorization", "Bearer " + gestaoToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"motivo":"Erro de digitação de zero extra confirmado","novoHodometro":15000}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tipoEvento").value("RETIFICACAO"))
				.andExpect(jsonPath("$.hodometro").value(15000));

		// Segunda retificação no mesmo evento
		mockMvc.perform(post("/api/v1/gestao/eventos/" + s1.eventoId() + "/retificacoes")
						.header("Authorization", "Bearer " + gestaoToken)
						.header("Idempotency-Key", UUID.randomUUID().toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"motivo":"Conferência física no pátio","novoHodometro":15080}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.hodometro").value(15080));

		// Divergências pendentes devem ter sido resolvidas
		mockMvc.perform(get("/api/v1/gestao/auditoria/eventos")
						.header("Authorization", "Bearer " + gestaoToken)
						.param("veiculoId", veiculo.veiculoId().toString())
						.param("apenasDivergenciasPendentes", "true"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.meta.totalElements").value(0));

		// Export CSV contém cabeçalho exato e nenhuma linha DIVERGENCIA_HODOMETRO
		MvcResult csvRes = mockMvc.perform(get("/api/v1/gestao/auditoria/eventos/export")
						.header("Authorization", "Bearer " + gestaoToken)
						.param("veiculoId", veiculo.veiculoId().toString()))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", containsString("text/csv")))
				.andExpect(header().string("Content-Disposition", "attachment; filename=\"auditoria-frota-2026-12.csv\""))
				.andReturn();

		String csv = csvRes.getResponse().getContentAsString();
		assertThat(csv).startsWith("evento_id,veiculo_id,placa,tipo_evento,registrado_em,hodometro,litros,preco_por_litro,valor_total,divergencia_pendente\n");
		assertThat(csv).doesNotContain("DIVERGENCIA_HODOMETRO");
		assertThat(csv).contains("GST-4C04");
		assertThat(csv).contains("RETIFICACAO");
	}
}
