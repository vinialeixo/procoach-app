package com.fitness.procoach.security.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Envio do link de recuperação de senha por e-mail (issue #146). Quando o SMTP
 * não está configurado, o canal fica inerte sem impedir a emissão do token.
 */
public interface PasswordResetMailer {

	boolean available();

	boolean send(ResetEmail email);

	record ResetEmail(UUID userId, String recipient, String token, Instant expiresAt) {
	}
}
