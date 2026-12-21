package com.fitness.procoach.security.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.fitness.procoach.security.domain.PasswordResetToken;
import com.fitness.procoach.security.domain.PasswordResetTokenRepository;

@Repository
class JpaPasswordResetTokenRepository implements PasswordResetTokenRepository {

	private final PasswordResetTokenJpaRepository jpa;

	JpaPasswordResetTokenRepository(PasswordResetTokenJpaRepository jpa) {
		this.jpa = jpa;
	}

	@Override
	public PasswordResetToken save(PasswordResetToken token) {
		return toDomain(jpa.save(toEntity(token)));
	}

	@Override
	public Optional<PasswordResetToken> findByTokenHash(String tokenHash) {
		return jpa.findByTokenHash(tokenHash).map(JpaPasswordResetTokenRepository::toDomain);
	}

	@Override
	public Optional<PasswordResetToken> findByTokenHashForUpdate(String tokenHash) {
		return jpa.findByTokenHashForUpdate(tokenHash).map(JpaPasswordResetTokenRepository::toDomain);
	}

	@Override
	public List<PasswordResetToken> findOpenByUserId(UUID userId) {
		return jpa.findByUserIdAndUsedAtIsNullAndRevokedAtIsNull(userId).stream()
				.map(JpaPasswordResetTokenRepository::toDomain)
				.toList();
	}

	private static PasswordResetTokenJpaEntity toEntity(PasswordResetToken token) {
		PasswordResetTokenJpaEntity entity = new PasswordResetTokenJpaEntity();
		entity.setId(token.getId());
		entity.setUserId(token.getUserId());
		entity.setTokenHash(token.getTokenHash());
		entity.setExpiresAt(token.getExpiresAt());
		entity.setUsedAt(token.getUsedAt());
		entity.setRevokedAt(token.getRevokedAt());
		entity.setCreatedAt(token.getCreatedAt());
		return entity;
	}

	private static PasswordResetToken toDomain(PasswordResetTokenJpaEntity entity) {
		return PasswordResetToken.reconstitute(
				entity.getId(),
				entity.getUserId(),
				entity.getTokenHash(),
				entity.getExpiresAt(),
				entity.getUsedAt(),
				entity.getRevokedAt(),
				entity.getCreatedAt());
	}
}
