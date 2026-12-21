package com.fitness.procoach.security.application;

/**
 * Exceção para limite de taxa (rate limit) ou bloqueio temporário (lockout)
 * em endpoints públicos de autenticação (HTTP 429 Too Many Requests).
 */
public class TooManyRequestsException extends RuntimeException {

	public static final String CODE_RATE_LIMITED = "RATE_LIMITED";
	public static final String CODE_ACCOUNT_LOCKED = "ACCOUNT_LOCKED";

	private final String code;
	private final long retryAfterSeconds;

	public TooManyRequestsException(String code, String message, long retryAfterSeconds) {
		super(message);
		this.code = code;
		this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
	}

	public String getCode() {
		return code;
	}

	public long getRetryAfterSeconds() {
		return retryAfterSeconds;
	}
}
