package com.fitness.procoach.athlete.application;

import java.util.List;
import java.util.UUID;

/**
 * Porta SPI para leitura resumida das dietas de um atleta (Issue #147).
 * Implementada pelo módulo {@code nutrition} para evitar dependência cíclica no
 * Spring Modulith.
 */
public interface AthleteDietSummaryProvider {

	List<AthleteApplicationService.ProtocolSummary.DietSummary> findDietSummariesByAthlete(UUID athleteId);
}
