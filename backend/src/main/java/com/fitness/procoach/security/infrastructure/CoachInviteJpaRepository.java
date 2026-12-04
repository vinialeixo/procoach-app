package com.fitness.procoach.security.infrastructure;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CoachInviteJpaRepository extends JpaRepository<CoachInviteJpaEntity, UUID> {

	Optional<CoachInviteJpaEntity> findByTokenHash(String tokenHash);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from CoachInviteJpaEntity i where i.tokenHash = :tokenHash")
	Optional<CoachInviteJpaEntity> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

	List<CoachInviteJpaEntity> findByCoachIdAndUsedAtIsNullAndRevokedAtIsNull(UUID coachId);

	List<CoachInviteJpaEntity> findByCoachId(UUID coachId);
}
