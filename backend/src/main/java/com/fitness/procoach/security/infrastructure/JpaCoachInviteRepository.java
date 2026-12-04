package com.fitness.procoach.security.infrastructure;

import com.fitness.procoach.security.domain.CoachInvite;
import com.fitness.procoach.security.domain.CoachInviteRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaCoachInviteRepository implements CoachInviteRepository {

	private final CoachInviteJpaRepository jpaRepository;

	public JpaCoachInviteRepository(CoachInviteJpaRepository jpaRepository) {
		this.jpaRepository = jpaRepository;
	}

	@Override
	@Transactional
	public CoachInvite save(CoachInvite invite) {
		return toDomain(jpaRepository.save(toEntity(invite)));
	}

	@Override
	@Transactional
	public Optional<CoachInvite> findByTokenHashForUpdate(String tokenHash) {
		return jpaRepository.findByTokenHashForUpdate(tokenHash).map(JpaCoachInviteRepository::toDomain);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<CoachInvite> findByTokenHash(String tokenHash) {
		return jpaRepository.findByTokenHash(tokenHash).map(JpaCoachInviteRepository::toDomain);
	}

	@Override
	@Transactional(readOnly = true)
	public List<CoachInvite> findOpenByCoachId(UUID coachId) {
		return jpaRepository.findByCoachIdAndUsedAtIsNullAndRevokedAtIsNull(coachId).stream()
				.map(JpaCoachInviteRepository::toDomain)
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<CoachInvite> findAllByCoachId(UUID coachId) {
		return jpaRepository.findByCoachId(coachId).stream()
				.map(JpaCoachInviteRepository::toDomain)
				.toList();
	}

	private static CoachInviteJpaEntity toEntity(CoachInvite invite) {
		CoachInviteJpaEntity entity = new CoachInviteJpaEntity();
		entity.setId(invite.getId());
		entity.setCoachId(invite.getCoachId());
		entity.setUserId(invite.getUserId());
		entity.setEmail(invite.getEmail());
		entity.setTokenHash(invite.getTokenHash());
		entity.setExpiresAt(invite.getExpiresAt());
		entity.setUsedAt(invite.getUsedAt());
		entity.setRevokedAt(invite.getRevokedAt());
		entity.setCreatedAt(invite.getCreatedAt());
		return entity;
	}

	private static CoachInvite toDomain(CoachInviteJpaEntity entity) {
		return CoachInvite.reconstitute(entity.getId(), entity.getCoachId(), entity.getUserId(), entity.getEmail(),
				entity.getTokenHash(), entity.getExpiresAt(), entity.getUsedAt(), entity.getRevokedAt(),
				entity.getCreatedAt());
	}
}
