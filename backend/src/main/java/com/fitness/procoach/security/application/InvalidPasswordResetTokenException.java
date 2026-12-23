package com.fitness.procoach.security.application;

/**
 * Lançada quando o token de recuperação de senha é inexistente, expirado,
 * revogado ou já utilizado.
 */
public class InvalidPasswordResetTokenException extends RuntimeException {

	public static final String CODE = "INVALID_PASSWORD_RESET_TOKEN";

	public InvalidPasswordResetTokenException() {
		super("Token de recuperação inválido ou expirado");
	}
}
