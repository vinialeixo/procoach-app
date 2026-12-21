package com.fitness.procoach.security.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Registro de refresh token emitido para uma sessão (família). Permite rotação
 * de uso único, detecção de reuso (revogando a família inteira) e logout.
 */
public class RefreshToken {

	private final UUID jti;
	private final UUID familyId;
	private final UUID userId;
	private final Instant issuedAt;
	private final Instant expiresAt;
	private Instant usedAt;
	private Instant revokedAt;

	private RefreshToken(UUID jti, UUID familyId, UUID userId, Instant issuedAt, Instant expiresAt, Instant usedAt,
			Instant revokedAt) {
		this.jti = jti;
		this.familyId = familyId;
		this.userId = userId;
		this.issuedAt = issuedAt;
		this.expiresAt = expiresAt;
		this.usedAt = usedAt;
		this.revokedAt = revokedAt;
	}

	public static RefreshToken issue(UUID jti, UUID familyId, UUID userId, Instant issuedAt, Instant expiresAt) {
		return new RefreshToken(jti, familyId, userId, issuedAt, expiresAt, null, null);
	}

	public static RefreshToken reconstruct(UUID jti, UUID familyId, UUID userId, Instant issuedAt, Instant expiresAt,
			Instant usedAt, Instant revokedAt) {
		return new RefreshToken(jti, familyId, userId, issuedAt, expiresAt, usedAt, revokedAt);
	}

	public void markUsed(Instant at) {
		this.usedAt = at;
	}

	public void revoke(Instant at) {
		if (this.revokedAt == null) {
			this.revokedAt = at;
		}
	}

	public boolean isUsed() {
		return usedAt != null;
	}

	public boolean isRevoked() {
		return revokedAt != null;
	}

	public boolean isExpired(Instant now) {
		return !now.isBefore(expiresAt);
	}

	public UUID getJti() {
		return jti;
	}

	public UUID getFamilyId() {
		return familyId;
	}

	public UUID getUserId() {
		return userId;
	}

	public Instant getIssuedAt() {
		return issuedAt;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

	public Instant getUsedAt() {
		return usedAt;
	}

	public Instant getRevokedAt() {
		return revokedAt;
	}
}
