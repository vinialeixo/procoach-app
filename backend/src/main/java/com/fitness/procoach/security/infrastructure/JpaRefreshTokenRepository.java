package com.fitness.procoach.security.infrastructure;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.fitness.procoach.security.domain.RefreshToken;
import com.fitness.procoach.security.domain.RefreshTokenRepository;

@Repository
class JpaRefreshTokenRepository implements RefreshTokenRepository {

	private final RefreshTokenJpaRepository jpa;

	JpaRefreshTokenRepository(RefreshTokenJpaRepository jpa) {
		this.jpa = jpa;
	}

	@Override
	public RefreshToken save(RefreshToken token) {
		RefreshTokenJpaEntity entity = toEntity(token);
		return toDomain(jpa.save(entity));
	}

	@Override
	public Optional<RefreshToken> findByJti(UUID jti) {
		return jpa.findById(jti).map(JpaRefreshTokenRepository::toDomain);
	}

	@Override
	public void revokeFamily(UUID familyId, Instant revokedAt) {
		jpa.revokeFamily(familyId, revokedAt);
	}

	@Override
	public void revokeAllByUserId(UUID userId, Instant revokedAt) {
		jpa.revokeAllByUserId(userId, revokedAt);
	}

	private static RefreshTokenJpaEntity toEntity(RefreshToken token) {
		RefreshTokenJpaEntity entity = new RefreshTokenJpaEntity();
		entity.setJti(token.getJti());
		entity.setFamilyId(token.getFamilyId());
		entity.setUserId(token.getUserId());
		entity.setIssuedAt(token.getIssuedAt());
		entity.setExpiresAt(token.getExpiresAt());
		entity.setUsedAt(token.getUsedAt());
		entity.setRevokedAt(token.getRevokedAt());
		return entity;
	}

	private static RefreshToken toDomain(RefreshTokenJpaEntity entity) {
		return RefreshToken.reconstruct(
				entity.getJti(),
				entity.getFamilyId(),
				entity.getUserId(),
				entity.getIssuedAt(),
				entity.getExpiresAt(),
				entity.getUsedAt(),
				entity.getRevokedAt());
	}
}
