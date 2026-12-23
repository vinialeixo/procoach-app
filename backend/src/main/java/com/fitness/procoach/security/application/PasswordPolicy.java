package com.fitness.procoach.security.application;

import java.nio.charset.StandardCharsets;

/**
 * Regras de senha do ProCoach. O BCrypt trunca silenciosamente entradas acima
 * de 72 bytes em UTF-8; validar o limite em bytes (e não apenas em caracteres)
 * evita falsa sensação de entropia e rejeições inesperadas.
 */
public final class PasswordPolicy {

	public static final int BCRYPT_MAX_UTF8_BYTES = 72;

	private PasswordPolicy() {
	}

	/**
	 * Garante que a senha não exceda 72 bytes em UTF-8. Lança
	 * {@link InvalidPasswordException} se exceder.
	 */
	public static void validateBcryptLimit(String rawPassword) {
		if (rawPassword == null) {
			return;
		}
		if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_UTF8_BYTES) {
			throw new InvalidPasswordException("A senha não pode exceder 72 bytes em UTF-8");
		}
	}
}
