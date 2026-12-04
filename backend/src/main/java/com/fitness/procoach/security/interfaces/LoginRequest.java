package com.fitness.procoach.security.interfaces;

import jakarta.validation.constraints.NotBlank;

/**
 * Credenciais de login (T-102/US-043). O campo {@code email} aceita e-mail ou
 * username (ex.: {@code admin}) para preservar o contrato já consumido pelo
 * front.
 */
public record LoginRequest(
		@NotBlank String email,
		@NotBlank String password) {
}
