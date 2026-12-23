package com.fitness.procoach.security.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência dos refresh tokens rotacionáveis. */
public interface RefreshTokenRepository {

	RefreshToken save(RefreshToken token);

	Optional<RefreshToken> findByJti(UUID jti);

	void revokeFamily(UUID familyId, Instant revokedAt);

	void revokeAllByUserId(UUID userId, Instant revokedAt);
}
