package com.fitness.procoach.athlete.application;

import java.util.List;
import java.util.UUID;

/**
 * Porta SPI para leitura resumida das avaliações físicas de um atleta (Issue #147).
 * Implementada pelo módulo {@code assessment} para evitar dependência cíclica no
 * Spring Modulith.
 */
public interface AthleteAssessmentSummaryProvider {

	List<AthleteApplicationService.ProtocolSummary.AssessmentSummary> findAssessmentSummariesByAthlete(UUID athleteId);
}
