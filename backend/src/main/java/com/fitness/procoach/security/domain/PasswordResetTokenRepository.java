package com.fitness.procoach.security.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência dos tokens de recuperação de senha. */
public interface PasswordResetTokenRepository {

	PasswordResetToken save(PasswordResetToken token);

	Optional<PasswordResetToken> findByTokenHash(String tokenHash);

	Optional<PasswordResetToken> findByTokenHashForUpdate(String tokenHash);

	List<PasswordResetToken> findOpenByUserId(UUID userId);
}
