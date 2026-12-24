package io.github.vndmtrx.frota.security;

import io.github.vndmtrx.frota.api.dto.DomainErrorCode;
import io.github.vndmtrx.frota.api.dto.ProblemDetailResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

	private static final String ERROR_TYPE_BASE = "https://api.a-que-ponto-chegamos.local/errors/";

	@Bean
	public SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			JwtAuthenticationFilter jwtAuthenticationFilter,
			AuthenticationEntryPoint authenticationEntryPoint,
			AccessDeniedHandler accessDeniedHandler,
			CorsConfigurationSource corsConfigurationSource
	) throws Exception {
		return http
				.csrf(AbstractHttpConfigurer::disable)
				.cors(cors -> cors.configurationSource(corsConfigurationSource))
				.sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
						.requestMatchers("/api/v1/auth/login", "/api/v1/auth/refresh").permitAll()
						.requestMatchers("/api/v1/gestao/**").hasRole("GESTAO_FROTA")
						.requestMatchers("/api/v1/**").authenticated()
						.anyRequest().denyAll()
				)
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint(authenticationEntryPoint)
						.accessDeniedHandler(accessDeniedHandler)
				)
				.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
				.build();
	}

	@Bean
	public AuthenticationEntryPoint problemAuthenticationEntryPoint(JsonMapper jsonMapper) {
		return (request, response, authException) -> {
			Object attr = request.getAttribute(JwtAuthenticationFilter.AUTH_EXCEPTION_ATTR);
			DomainErrorCode errorCode = DomainErrorCode.CREDENCIAIS_INVALIDAS;
			String detail = "Autenticação obrigatória para acessar este recurso.";
			String title = "Autenticação necessária";

			if (attr instanceof AuthException authEx) {
				errorCode = authEx.getErrorCode();
				detail = authEx.getMessage();
				title = errorCode == DomainErrorCode.TOKEN_EXPIRADO ? "Token expirado" : "Credenciais inválidas";
			}

			writeProblem(response, request, jsonMapper, HttpServletResponse.SC_UNAUTHORIZED, errorCode, title, detail);
		};
	}

	@Bean
	public AccessDeniedHandler problemAccessDeniedHandler(JsonMapper jsonMapper) {
		return (request, response, accessDeniedException) -> writeProblem(
				response,
				request,
				jsonMapper,
				HttpServletResponse.SC_FORBIDDEN,
				DomainErrorCode.RETIFICACAO_NAO_AUTORIZADA,
				"Acesso restrito ao Setor de Gestão da Frota",
				"Esta operação é exclusiva do Setor de Gestão da Frota (ROLE_GESTAO_FROTA)."
		);
	}

	@Bean
	public CorsConfigurationSource corsConfigurationSource(
			@Value("${frota.security.cors-allowed-origins:http://localhost:5173}") String allowedOrigins
	) {
		CorsConfiguration config = new CorsConfiguration();
		List<String> origins = Arrays.stream(allowedOrigins.split(","))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.toList();
		config.setAllowedOrigins(origins);
		config.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Correlation-Id"));
		config.setExposedHeaders(List.of("Content-Disposition", "X-Correlation-Id"));
		config.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

	private static void writeProblem(
			HttpServletResponse response,
			HttpServletRequest request,
			JsonMapper jsonMapper,
			int status,
			DomainErrorCode errorCode,
			String title,
			String detail
	) throws IOException {
		ProblemDetailResponse body = new ProblemDetailResponse(
				ERROR_TYPE_BASE + errorCode.name().toLowerCase().replace('_', '-'),
				title,
				status,
				detail,
				request.getRequestURI(),
				errorCode,
				null
		);
		response.setStatus(status);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.getWriter().write(jsonMapper.writeValueAsString(body));
	}
}
