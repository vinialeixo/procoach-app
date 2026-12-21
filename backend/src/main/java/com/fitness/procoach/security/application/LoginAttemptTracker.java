package com.fitness.procoach.security.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Controle de lockout temporário progressivo após N falhas consecutivas de
 * login para um identificador (e-mail ou username). A cada falha a partir do
 * limite, a duração do bloqueio dobra até o teto configurado.
 */
@Component
public class LoginAttemptTracker {

	private final boolean enabled;
	private final int maxFailedAttempts;
	private final Duration initialLockout;
	private final Duration maxLockout;
	private final Clock clock;
	private final ConcurrentMap<String, AttemptState> attempts = new ConcurrentHashMap<>();

	@Autowired
	public LoginAttemptTracker(
			@Value("${procoach.security.lockout.enabled:true}") boolean enabled,
			@Value("${procoach.security.lockout.max-attempts:5}") int maxFailedAttempts,
			@Value("${procoach.security.lockout.initial-duration:PT1M}") Duration initialLockout,
			@Value("${procoach.security.lockout.max-duration:PT30M}") Duration maxLockout) {
		this(enabled, maxFailedAttempts, initialLockout, maxLockout, Clock.systemUTC());
	}

	LoginAttemptTracker(boolean enabled, int maxFailedAttempts, Duration initialLockout, Duration maxLockout,
			Clock clock) {
		this.enabled = enabled;
		this.maxFailedAttempts = maxFailedAttempts;
		this.initialLockout = initialLockout;
		this.maxLockout = maxLockout;
		this.clock = clock;
	}

	/**
	 * Verifica se o identificador está bloqueado. Se estiver, lança
	 * {@link TooManyRequestsException} com {@code Retry-After}.
	 */
	public void checkNotLocked(String login) {
		if (!enabled) {
			return;
		}
		String key = normalize(login);
		if (key.isEmpty()) {
			return;
		}
		AttemptState state = attempts.get(key);
		if (state == null || state.lockedUntil == null) {
			return;
		}
		Instant now = clock.instant();
		if (now.isBefore(state.lockedUntil)) {
			long retryAfter = Math.max(1L, Duration.between(now, state.lockedUntil).toSeconds());
			throw new TooManyRequestsException(
					TooManyRequestsException.CODE_ACCOUNT_LOCKED,
					"Conta temporariamente bloqueada por excesso de tentativas falhas. Tente novamente mais tarde.",
					retryAfter);
		}
	}

	/** Registra uma tentativa falha e aplica lockout progressivo ao atingir o limite. */
	public void recordFailure(String login) {
		if (!enabled) {
			return;
		}
		String key = normalize(login);
		if (key.isEmpty()) {
			return;
		}
		Instant now = clock.instant();
		attempts.compute(key, (k, existing) -> {
			int failures = (existing == null ? 0 : existing.failures) + 1;
			Instant lockedUntil = null;
			if (failures >= maxFailedAttempts) {
				int exponent = Math.min(failures - maxFailedAttempts, 10);
				long multiplier = 1L << exponent;
				Duration duration = initialLockout.multipliedBy(multiplier);
				if (duration.compareTo(maxLockout) > 0) {
					duration = maxLockout;
				}
				lockedUntil = now.plus(duration);
			}
			return new AttemptState(failures, lockedUntil);
		});
	}

	/** Limpa o histórico de falhas após login bem-sucedido. */
	public void recordSuccess(String login) {
		String key = normalize(login);
		if (!key.isEmpty()) {
			attempts.remove(key);
		}
	}

	/** Limpa todos os estados (útil em testes). */
	public void reset() {
		attempts.clear();
	}

	private static String normalize(String login) {
		return login == null ? "" : login.trim().toLowerCase(Locale.ROOT);
	}

	private record AttemptState(int failures, Instant lockedUntil) {
	}
}
