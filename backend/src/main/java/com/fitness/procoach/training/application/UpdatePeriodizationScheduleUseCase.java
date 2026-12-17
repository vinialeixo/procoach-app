package com.fitness.procoach.training.application;

import java.util.List;
import java.util.UUID;

import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.training.domain.model.Microcycle;
import com.fitness.procoach.training.domain.model.Periodization;
import com.fitness.procoach.training.domain.model.WeeklySplit;
import com.fitness.procoach.training.domain.repository.PeriodizationRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Atualiza o esquema semanal de microciclos e/ou divisao muscular ({@link WeeklySplit})
 * de uma {@link Periodization} (T-119).
 */
@Service
@Transactional
public class UpdatePeriodizationScheduleUseCase {

	private final PeriodizationRepository periodizationRepository;

	private final TrainingOwnershipGuard ownershipGuard;

	private final AuditService auditService;

	public UpdatePeriodizationScheduleUseCase(PeriodizationRepository periodizationRepository,
			TrainingOwnershipGuard ownershipGuard, AuditService auditService) {
		this.periodizationRepository = periodizationRepository;
		this.ownershipGuard = ownershipGuard;
		this.auditService = auditService;
	}

	public Periodization execute(UUID periodizationId, UUID userId, List<Microcycle> microcycles,
			List<WeeklySplit> weeklySplits) {
		Periodization periodization = this.periodizationRepository.findById(periodizationId)
			.filter(p -> !p.isDeleted())
			.orElseThrow(() -> new TrainingResourceNotFoundException("Periodization not found: " + periodizationId));

		this.ownershipGuard.requireResourceOwnedByCoach(periodization.getAthleteId(), userId);

		if (microcycles != null) {
			periodization.updateMicrocycles(microcycles);
		}
		if (weeklySplits != null) {
			periodization.updateWeeklySplits(weeklySplits);
		}

		Periodization saved = this.periodizationRepository.save(periodization);
		this.auditService.record("Periodization", saved.getId(), saved.getAthleteId(),
				"PERIODIZATION_SCHEDULE_UPDATED", userId,
				AuditData.of("microcyclesCount", saved.getMicrocycles().size(),
						"weeklySplitsCount", saved.getWeeklySplits().size()));
		return saved;
	}

}
