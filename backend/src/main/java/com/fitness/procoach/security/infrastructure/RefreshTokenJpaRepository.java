package com.fitness.procoach.security.infrastructure;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RefreshTokenJpaRepository extends JpaRepository<RefreshTokenJpaEntity, UUID> {

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update RefreshTokenJpaEntity t set t.revokedAt = :revokedAt where t.familyId = :familyId and t.revokedAt is null")
	void revokeFamily(@Param("familyId") UUID familyId, @Param("revokedAt") Instant revokedAt);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update RefreshTokenJpaEntity t set t.revokedAt = :revokedAt where t.userId = :userId and t.revokedAt is null")
	void revokeAllByUserId(@Param("userId") UUID userId, @Param("revokedAt") Instant revokedAt);
}
