package com.fitness.procoach.security.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Token de uso único para recuperação de senha (issue #146). Apenas o hash
 * SHA-256 do token é persistido. Vale até {@code expiresAt}, uma única vez, e é
 * revogado quando um novo pedido de recuperação é gerado para o mesmo usuário.
 */
public final class PasswordResetToken {

	private final UUID id;
	private final UUID userId;
	private final String tokenHash;
	private final Instant expiresAt;
	private Instant usedAt;
	private Instant revokedAt;
	private final Instant createdAt;

	private PasswordResetToken(UUID id, UUID userId, String tokenHash, Instant expiresAt, Instant usedAt,
			Instant revokedAt, Instant createdAt) {
		this.id = Objects.requireNonNull(id, "id");
		this.userId = Objects.requireNonNull(userId, "userId");
		this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
		this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
		this.usedAt = usedAt;
		this.revokedAt = revokedAt;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
	}

	public static PasswordResetToken create(UUID userId, String tokenHash, Instant now, Instant expiresAt) {
		if (tokenHash == null || tokenHash.isBlank()) {
			throw new IllegalArgumentException("tokenHash must not be blank");
		}
		if (!expiresAt.isAfter(now)) {
			throw new IllegalArgumentException("expiresAt must be in the future");
		}
		return new PasswordResetToken(UUID.randomUUID(), userId, tokenHash, expiresAt, null, null, now);
	}

	public static PasswordResetToken reconstitute(UUID id, UUID userId, String tokenHash, Instant expiresAt,
			Instant usedAt, Instant revokedAt, Instant createdAt) {
		return new PasswordResetToken(id, userId, tokenHash, expiresAt, usedAt, revokedAt, createdAt);
	}

	/** Utilizável: não usado, não revogado e dentro do prazo. */
	public boolean isUsable(Instant now) {
		return usedAt == null && revokedAt == null && now.isBefore(expiresAt);
	}

	public void markUsed(Instant now) {
		if (!isUsable(now)) {
			throw new IllegalStateException("Password reset token is not usable");
		}
		this.usedAt = now;
	}

	public void revoke(Instant now) {
		if (usedAt == null && revokedAt == null) {
			this.revokedAt = now;
		}
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getTokenHash() {
		return tokenHash;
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

	public Instant getCreatedAt() {
		return createdAt;
	}
}
