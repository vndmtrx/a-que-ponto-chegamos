package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.TestcontainersConfiguration;
import io.github.vndmtrx.frota.api.dto.AuthTokenResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression test for concurrent refresh token rotation in {@code RefreshTokenRedisService}:
 * presenting the same refresh token concurrently must allow at most one 200 OK rotation and
 * reject/revoke concurrent replays instead of minting multiple active token chains.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class RefreshTokenConcurrencyRegressionTest {

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper jsonMapper;

	private final HttpClient http = HttpClient.newHttpClient();

	private HttpResponse<String> postJson(String path, String json) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
				.header("Content-Type", "application/json")
				.header("Accept", "application/json, application/problem+json")
				.POST(HttpRequest.BodyPublishers.ofString(json))
				.build();
		return http.send(req, HttpResponse.BodyHandlers.ofString());
	}

	@Test
	void concurrentRefreshWithSameTokenMustAllowAtMostOneSuccessAndRevokeFamilyOnReuse() throws Exception {
		HttpResponse<String> loginRes = postJson("/api/v1/auth/login", "{\"usuario\":\"condutor.ok\",\"senha\":\"senha123\"}");
		assertThat(loginRes.statusCode()).isEqualTo(200);
		String refreshToken = jsonMapper.readValue(loginRes.body(), AuthTokenResponse.class).refreshToken();

		int threads = 4;
		CyclicBarrier barrier = new CyclicBarrier(threads);
		List<HttpResponse<String>> responses = new ArrayList<>();
		try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
			List<Future<HttpResponse<String>>> futures = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				futures.add(pool.submit(() -> {
					barrier.await();
					return postJson("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}");
				}));
			}
			for (Future<HttpResponse<String>> f : futures) {
				responses.add(f.get());
			}
		}

		long okCount = responses.stream().filter(r -> r.statusCode() == 200).count();
		long unauthCount = responses.stream().filter(r -> r.statusCode() == 401).count();
		assertThat(okCount)
				.as("Only one concurrent refresh request may rotate a single-use refresh token")
				.isLessThanOrEqualTo(1L);
		assertThat(unauthCount).isEqualTo(threads - okCount);
	}
}
