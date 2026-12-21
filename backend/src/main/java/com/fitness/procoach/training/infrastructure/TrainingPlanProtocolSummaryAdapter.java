package com.fitness.procoach.training.infrastructure;

import com.fitness.procoach.athlete.application.AthleteApplicationService.ProtocolSummary.TrainingPlanSummary;
import com.fitness.procoach.athlete.application.AthleteTrainingPlanSummaryProvider;
import com.fitness.procoach.training.application.TrainingQueryService;
import com.fitness.procoach.training.domain.model.TrainingStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Adaptador SPI do módulo {@code training} para o resumo de protocolos do
 * atleta (Issue #147).
 */
@Component
public class TrainingPlanProtocolSummaryAdapter implements AthleteTrainingPlanSummaryProvider {

	private final TrainingQueryService trainingQueryService;

	public TrainingPlanProtocolSummaryAdapter(TrainingQueryService trainingQueryService) {
		this.trainingQueryService = trainingQueryService;
	}

	@Override
	public List<TrainingPlanSummary> findTrainingPlanSummariesByAthlete(UUID athleteId) {
		return trainingQueryService.findTrainingPlansByAthlete(athleteId).stream()
				.filter(tp -> !tp.isDeleted())
				.map(tp -> new TrainingPlanSummary(
						tp.getId(),
						tp.getName(),
						tp.getStatus().name(),
						tp.getStatus() == TrainingStatus.ACTIVE,
						tp.getPeriodizationId(),
						tp.getVersion()))
				.toList();
	}
}
