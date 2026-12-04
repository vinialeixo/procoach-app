package com.fitness.procoach.security.application;

/**
 * Senha informada é inválida: senha atual ausente/incorreta, tamanho fora de
 * 8–72 ou tentativa de reutilizar a senha default {@code procoach} (HTTP 400).
 */
public class InvalidPasswordException extends RuntimeException {

	public static final String CODE = "INVALID_PASSWORD";

	public InvalidPasswordException(String message) {
		super(message);
	}
}
