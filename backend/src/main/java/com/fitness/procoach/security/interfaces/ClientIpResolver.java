package com.fitness.procoach.security.interfaces;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Resolve o endereço IP do cliente para fins de rate limiting. Usa o primeiro
 * IP de {@code X-Forwarded-For} quando presente (atrás de reverse proxy),
 * caindo para {@link HttpServletRequest#getRemoteAddr()}.
 */
final class ClientIpResolver {

	private ClientIpResolver() {
	}

	static String resolve(HttpServletRequest request) {
		if (request == null) {
			return "unknown";
		}
		String forwarded = request.getHeader("X-Forwarded-For");
		if (forwarded != null && !forwarded.isBlank()) {
			int comma = forwarded.indexOf(',');
			String first = comma > 0 ? forwarded.substring(0, comma) : forwarded;
			if (!first.isBlank()) {
				return first.trim();
			}
		}
		String remote = request.getRemoteAddr();
		return (remote == null || remote.isBlank()) ? "unknown" : remote;
	}
}
