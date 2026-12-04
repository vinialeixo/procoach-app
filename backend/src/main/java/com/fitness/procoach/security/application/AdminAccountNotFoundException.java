package com.fitness.procoach.security.application;

/** Conta de administrador inexistente (HTTP 404). */
public class AdminAccountNotFoundException extends RuntimeException {

	public static final String CODE = "ADMIN_NOT_FOUND";

	public AdminAccountNotFoundException() {
		super("Administrador não encontrado");
	}
}
