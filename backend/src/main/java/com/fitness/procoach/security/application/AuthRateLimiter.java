package com.fitness.procoach.security.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Limitador de taxa (token bucket por janela fixa deslizante) para endpoints
 * públicos de autenticação ({@code /login}, {@code /mfa/verify} e convites).
 * Protege contra força bruta e enumeração de tokens por IP ou identificador.
 */
@Component
public class AuthRateLimiter {

	private final boolean enabled;
	private final int maxRequests;
	private final Duration window;
	private final Clock clock;
	private final ConcurrentMap<String, Bucket> buckets = new ConcurrentHashMap<>();

	@Autowired
	public AuthRateLimiter(
			@Value("${procoach.security.rate-limit.enabled:true}") boolean enabled,
			@Value("${procoach.security.rate-limit.max-requests:60}") int maxRequests,
			@Value("${procoach.security.rate-limit.window:PT1M}") Duration window) {
		this(enabled, maxRequests, window, Clock.systemUTC());
	}

	AuthRateLimiter(boolean enabled, int maxRequests, Duration window, Clock clock) {
		this.enabled = enabled;
		this.maxRequests = maxRequests;
		this.window = window;
		this.clock = clock;
	}

	/**
	 * Consome uma permissão para a chave informada (ex.: {@code "login:ip:1.2.3.4"}).
	 * Lança {@link TooManyRequestsException} se o limite da janela foi atingido.
	 */
	public void checkAllowed(String key) {
		if (!enabled || key == null || key.isBlank()) {
			return;
		}
		Instant now = clock.instant();
		Bucket bucket = buckets.compute(key, (k, existing) -> {
			if (existing == null || !now.isBefore(existing.windowEnd)) {
				return new Bucket(1, now.plus(window));
			}
			return new Bucket(existing.count + 1, existing.windowEnd);
		});
		if (bucket.count > maxRequests) {
			long retryAfter = Math.max(1L, Duration.between(now, bucket.windowEnd).toSeconds());
			throw new TooManyRequestsException(
					TooManyRequestsException.CODE_RATE_LIMITED,
					"Muitas requisições. Tente novamente em alguns instantes.",
					retryAfter);
		}
	}

	/** Limpa todos os buckets (útil em testes). */
	public void reset() {
		buckets.clear();
	}

	private record Bucket(int count, Instant windowEnd) {
	}
}
