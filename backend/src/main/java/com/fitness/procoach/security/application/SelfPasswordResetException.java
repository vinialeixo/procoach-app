package com.fitness.procoach.security.application;

/**
 * O endpoint de reset de senha não pode ser usado na própria conta: a troca
 * exige a senha atual em {@code PUT /admin/me/password} (HTTP 400).
 */
public class SelfPasswordResetException extends RuntimeException {

	public static final String CODE = "SELF_PASSWORD_RESET_NOT_ALLOWED";

	public SelfPasswordResetException() {
		super("Use a troca da própria senha informando a senha atual; o reset é exclusivo para outros admins");
	}
}
