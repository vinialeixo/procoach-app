package com.fitness.procoach.nutrition.infrastructure;

import com.fitness.procoach.athlete.application.AthleteApplicationService.ProtocolSummary.DietSummary;
import com.fitness.procoach.athlete.application.AthleteDietSummaryProvider;
import com.fitness.procoach.nutrition.application.DietApplicationService;
import com.fitness.procoach.nutrition.domain.DietStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Adaptador SPI do módulo {@code nutrition} para o resumo de protocolos do
 * atleta (Issue #147).
 */
@Component
public class DietProtocolSummaryAdapter implements AthleteDietSummaryProvider {

	private final DietApplicationService dietApplicationService;

	public DietProtocolSummaryAdapter(DietApplicationService dietApplicationService) {
		this.dietApplicationService = dietApplicationService;
	}

	@Override
	public List<DietSummary> findDietSummariesByAthlete(UUID athleteId) {
		return dietApplicationService.historyByAthlete(athleteId).stream()
				.filter(diet -> !diet.isDeleted())
				.map(diet -> new DietSummary(
						diet.id().value(),
						diet.objective().name(),
						diet.status().name(),
						diet.status() == DietStatus.APPROVED,
						diet.version()))
				.toList();
	}
}
