package io.github.vndmtrx.frota.infrastructure.observability;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdFilterTest {

	private final CorrelationIdFilter filter = new CorrelationIdFilter();

	@Test
	void geraCorrelationIdQuandoAusenteELimpaMdcAoFinal() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/veiculos");
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> mdcDuranteRequisicao = new AtomicReference<>();

		FilterChain chain = (req, res) -> mdcDuranteRequisicao.set(MDC.get(CorrelationIdFilter.MDC_KEY));

		filter.doFilter(request, response, chain);

		String header = response.getHeader(CorrelationIdFilter.CORRELATION_ID_HEADER);
		assertThat(header).isNotBlank();
		assertThat(mdcDuranteRequisicao.get()).isEqualTo(header);
		assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
	}

	@Test
	void propagaCorrelationIdValidoRecebidoNoHeader() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/veiculos");
		request.addHeader(CorrelationIdFilter.CORRELATION_ID_HEADER, "req-odd-2026-001");
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> mdcDuranteRequisicao = new AtomicReference<>();

		FilterChain chain = (req, res) -> mdcDuranteRequisicao.set(MDC.get(CorrelationIdFilter.MDC_KEY));

		filter.doFilter(request, response, chain);

		assertThat(response.getHeader(CorrelationIdFilter.CORRELATION_ID_HEADER)).isEqualTo("req-odd-2026-001");
		assertThat(mdcDuranteRequisicao.get()).isEqualTo("req-odd-2026-001");
		assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
	}

	@Test
	void substituiCorrelationIdInvalidoComCaracteresDeControle() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/veiculos");
		request.addHeader(CorrelationIdFilter.CORRELATION_ID_HEADER, "bad\nid");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, (req, res) -> {});

		String header = response.getHeader(CorrelationIdFilter.CORRELATION_ID_HEADER);
		assertThat(header).isNotBlank().isNotEqualTo("bad\nid");
		assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
	}
}
