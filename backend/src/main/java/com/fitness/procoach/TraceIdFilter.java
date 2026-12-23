package com.fitness.procoach;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Popula {@code traceId} no MDC para correlação de logs por requisição HTTP.
 * Reaproveita {@code X-Trace-Id} ou {@code X-Request-Id} quando enviados pelo
 * cliente/proxy; caso contrário gera um identificador curto.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

	public static final String MDC_KEY = "traceId";
	public static final String HEADER_TRACE_ID = "X-Trace-Id";
	public static final String HEADER_REQUEST_ID = "X-Request-Id";
	private static final int MAX_TRACE_ID_LENGTH = 64;

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		String traceId = resolveTraceId(request);
		MDC.put(MDC_KEY, traceId);
		response.setHeader(HEADER_TRACE_ID, traceId);
		try {
			filterChain.doFilter(request, response);
		} finally {
			MDC.remove(MDC_KEY);
		}
	}

	private static String resolveTraceId(HttpServletRequest request) {
		String candidate = firstNonBlank(request.getHeader(HEADER_TRACE_ID), request.getHeader(HEADER_REQUEST_ID));
		if (candidate != null) {
			String sanitized = candidate.trim().replaceAll("[^a-zA-Z0-9._-]", "");
			if (!sanitized.isEmpty()) {
				return sanitized.length() > MAX_TRACE_ID_LENGTH
						? sanitized.substring(0, MAX_TRACE_ID_LENGTH)
						: sanitized;
			}
		}
		return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
	}

	private static String firstNonBlank(String first, String second) {
		if (first != null && !first.isBlank()) {
			return first;
		}
		if (second != null && !second.isBlank()) {
			return second;
		}
		return null;
	}
}
