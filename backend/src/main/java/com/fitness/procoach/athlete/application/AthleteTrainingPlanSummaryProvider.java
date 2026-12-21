package com.fitness.procoach.athlete.application;

import java.util.List;
import java.util.UUID;

/**
 * Porta SPI para leitura resumida dos planos de treino de um atleta (Issue #147).
 * Implementada pelo módulo {@code training} para evitar dependência cíclica no
 * Spring Modulith.
 */
public interface AthleteTrainingPlanSummaryProvider {

	List<AthleteApplicationService.ProtocolSummary.TrainingPlanSummary> findTrainingPlanSummariesByAthlete(
			UUID athleteId);
}
