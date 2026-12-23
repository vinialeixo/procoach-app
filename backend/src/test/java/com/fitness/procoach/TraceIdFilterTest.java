package com.fitness.procoach;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TraceIdFilterTest {

	private final TraceIdFilter filter = new TraceIdFilter();

	@Test
	void generatesTraceIdSetsResponseHeaderAndClearsMdc() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> captured = new AtomicReference<>();

		filter.doFilter(request, response, (req, res) -> captured.set(MDC.get(TraceIdFilter.MDC_KEY)));

		assertThat(captured.get()).isNotBlank().hasSize(16);
		assertThat(response.getHeader(TraceIdFilter.HEADER_TRACE_ID)).isEqualTo(captured.get());
		assertThat(MDC.get(TraceIdFilter.MDC_KEY)).isNull();
	}

	@Test
	void reusesIncomingTraceIdHeader() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.addHeader(TraceIdFilter.HEADER_TRACE_ID, "req-abc-123");
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> captured = new AtomicReference<>();

		filter.doFilter(request, response, (req, res) -> captured.set(MDC.get(TraceIdFilter.MDC_KEY)));

		assertThat(captured.get()).isEqualTo("req-abc-123");
		assertThat(response.getHeader(TraceIdFilter.HEADER_TRACE_ID)).isEqualTo("req-abc-123");
		assertThat(MDC.get(TraceIdFilter.MDC_KEY)).isNull();
	}

	@Test
	void fallsBackToRequestIdHeader() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.addHeader(TraceIdFilter.HEADER_REQUEST_ID, "proxy-999");
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> captured = new AtomicReference<>();

		filter.doFilter(request, response, (req, res) -> captured.set(MDC.get(TraceIdFilter.MDC_KEY)));

		assertThat(captured.get()).isEqualTo("proxy-999");
		assertThat(response.getHeader(TraceIdFilter.HEADER_TRACE_ID)).isEqualTo("proxy-999");
		assertThat(MDC.get(TraceIdFilter.MDC_KEY)).isNull();
	}
}
