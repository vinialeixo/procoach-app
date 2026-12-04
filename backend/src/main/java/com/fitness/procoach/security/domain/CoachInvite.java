package com.fitness.procoach.security.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Convite de uso único para o coach definir a própria senha. O token em si nunca
 * é guardado — só o hash. Vale até {@code expiresAt}, uma única vez, e é revogado
 * quando o admin reenvia ou revoga o convite (US-043/T-103).
 */
public final class CoachInvite {

	private final UUID id;
	private final UUID coachId;
	private final UUID userId;
	private final String email;
	private final String tokenHash;
	private final Instant expiresAt;
	private Instant usedAt;
	private Instant revokedAt;
	private final Instant createdAt;

	private CoachInvite(UUID id, UUID coachId, UUID userId, String email, String tokenHash, Instant expiresAt,
			Instant usedAt, Instant revokedAt, Instant createdAt) {
		this.id = Objects.requireNonNull(id, "id");
		this.coachId = Objects.requireNonNull(coachId, "coachId");
		this.userId = Objects.requireNonNull(userId, "userId");
		this.email = Objects.requireNonNull(email, "email");
		this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
		this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
		this.usedAt = usedAt;
		this.revokedAt = revokedAt;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
	}

	public static CoachInvite create(UUID coachId, UUID userId, String email, String tokenHash, Instant now,
			Instant expiresAt) {
		if (email == null || email.isBlank()) {
			throw new IllegalArgumentException("email must not be blank");
		}
		if (!expiresAt.isAfter(now)) {
			throw new IllegalArgumentException("expiresAt must be in the future");
		}
		return new CoachInvite(UUID.randomUUID(), coachId, userId, email, tokenHash, expiresAt, null, null, now);
	}

	public static CoachInvite reconstitute(UUID id, UUID coachId, UUID userId, String email, String tokenHash,
			Instant expiresAt, Instant usedAt, Instant revokedAt, Instant createdAt) {
		return new CoachInvite(id, coachId, userId, email, tokenHash, expiresAt, usedAt, revokedAt, createdAt);
	}

	/** Pendente: não usado, não revogado e ainda dentro do prazo. */
	public boolean isUsable(Instant now) {
		return usedAt == null && revokedAt == null && now.isBefore(expiresAt);
	}

	public void markUsed(Instant now) {
		if (!isUsable(now)) {
			throw new IllegalStateException("Invite is not usable");
		}
		this.usedAt = now;
	}

	/** Revoga um convite pendente; convite já usado ou revogado não muda. */
	public void revoke(Instant now) {
		if (usedAt == null && revokedAt == null) {
			this.revokedAt = now;
		}
	}

	public UUID getId() {
		return id;
	}

	public UUID getCoachId() {
		return coachId;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getEmail() {
		return email;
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
