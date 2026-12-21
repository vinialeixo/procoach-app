package com.fitness.procoach.training.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.training.domain.model.Microcycle;
import com.fitness.procoach.training.domain.model.Periodization;
import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.model.TrainingPlan;
import com.fitness.procoach.training.domain.model.TrainingStatus;
import com.fitness.procoach.training.domain.repository.PeriodizationRepository;
import com.fitness.procoach.training.domain.repository.TrainingPlanRepository;
import com.fitness.procoach.training.domain.repository.TrainingRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gera automaticamente sessoes de treino semanais a partir das sessoes-template de uma
 * versao do {@link TrainingPlan} (T-119). Operacao idempotente: nunca sobrescreve sessoes
 * ja existentes na semana/dia para o mesmo template.
 */
@Service
@Transactional
public class GenerateWeeklyTrainingsUseCase {

	private final TrainingPlanRepository trainingPlanRepository;

	private final PeriodizationRepository periodizationRepository;

	private final TrainingRepository trainingRepository;

	private final TrainingOwnershipGuard ownershipGuard;

	private final AuditService auditService;

	public GenerateWeeklyTrainingsUseCase(TrainingPlanRepository trainingPlanRepository,
			PeriodizationRepository periodizationRepository, TrainingRepository trainingRepository,
			TrainingOwnershipGuard ownershipGuard, AuditService auditService) {
		this.trainingPlanRepository = trainingPlanRepository;
		this.periodizationRepository = periodizationRepository;
		this.trainingRepository = trainingRepository;
		this.ownershipGuard = ownershipGuard;
		this.auditService = auditService;
	}

	public List<Training> execute(UUID planId, UUID userId, Integer fromWeek, Integer toWeek) {
		TrainingPlan plan = this.trainingPlanRepository.findById(planId)
			.filter(p -> !p.isDeleted())
			.orElseThrow(() -> new TrainingResourceNotFoundException("TrainingPlan not found: " + planId));

		this.ownershipGuard.requireResourceOwnedByCoach(plan.getAthleteId(), userId);

		if (plan.getStatus() != TrainingStatus.DRAFT && plan.getStatus() != TrainingStatus.IN_REVIEW) {
			throw new IllegalStateException(
					"Plan version is " + plan.getStatus() + "; create a new version to generate weeks");
		}

		Periodization periodization = this.periodizationRepository.findById(plan.getPeriodizationId())
			.filter(p -> !p.isDeleted())
			.orElseThrow(() -> new TrainingResourceNotFoundException(
					"Periodization not found: " + plan.getPeriodizationId()));

		int startWeek = fromWeek != null ? fromWeek : 1;
		int defaultEndWeek = periodization.getMicrocycles().isEmpty() ? periodization.totalWeeks()
				: periodization.getMicrocycles().stream().mapToInt(Microcycle::weekNumber).max()
					.orElse(periodization.totalWeeks());
		int endWeek = toWeek != null ? toWeek : defaultEndWeek;

		if (startWeek < 1) {
			throw new IllegalArgumentException("fromWeek must be >= 1, got: " + startWeek);
		}
		if (endWeek < startWeek) {
			throw new IllegalArgumentException("toWeek (" + endWeek + ") must be >= fromWeek (" + startWeek + ")");
		}

		List<Training> allSessions = this.trainingRepository.findByPlanIdAndDeletedFalse(plan.getId());
		List<Training> templates = allSessions.stream().filter(Training::isTemplate).toList();
		if (templates.isEmpty()) {
			throw new IllegalStateException("No template sessions found for plan: " + planId);
		}

		Set<String> existingSlots = new HashSet<>();
		for (Training session : allSessions) {
			if (!session.isTemplate()) {
				existingSlots.add(slotKey(session.getWeekNumber(), session.getDayOfWeek(),
						session.getTemplateTrainingId()));
			}
		}

		List<Training> generated = new ArrayList<>();
		for (int week = startWeek; week <= endWeek; week++) {
			for (Training template : templates) {
				String key = slotKey(week, template.getDayOfWeek(), template.getId());
				if (existingSlots.contains(key)) {
					continue;
				}
				Training instance = template.instantiateForWeek(week);
				generated.add(this.trainingRepository.save(instance));
				existingSlots.add(key);
			}
		}

		this.auditService.record("TrainingPlan", plan.getId(), plan.getAthleteId(), "TRAINING_WEEKS_GENERATED", userId,
				AuditData.of("fromWeek", startWeek, "toWeek", endWeek, "templatesCount", templates.size(),
						"generatedCount", generated.size()));

		return generated;
	}

	private static String slotKey(int weekNumber, int dayOfWeek, UUID templateTrainingId) {
		return weekNumber + ":" + dayOfWeek + ":" + templateTrainingId;
	}

}
