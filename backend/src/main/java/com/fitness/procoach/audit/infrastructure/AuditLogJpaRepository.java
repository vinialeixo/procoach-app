package com.fitness.procoach.audit.infrastructure;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogJpaRepository extends JpaRepository<AuditLogJpaEntity, UUID> {

	List<AuditLogJpaEntity> findByAggregateIdOrderByOccurredAtAscSequenceAsc(UUID aggregateId);

	List<AuditLogJpaEntity> findAllByOrderByOccurredAtAscSequenceAsc();

	List<AuditLogJpaEntity> findByAthleteIdOrderByOccurredAtDescSequenceDesc(UUID athleteId);
}
