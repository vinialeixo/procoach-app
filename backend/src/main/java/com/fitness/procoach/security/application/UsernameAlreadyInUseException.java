package com.fitness.procoach.security.application;

/** Username já usado por outra credencial (HTTP 409). */
public class UsernameAlreadyInUseException extends RuntimeException {

	public static final String CODE = "USERNAME_IN_USE";

	public UsernameAlreadyInUseException(String username) {
		super("O usuário " + username + " já está em uso. Escolha outro.");
	}
}
