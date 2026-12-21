package com.fitness.procoach.training.application;

import java.util.UUID;

/**
 * Evento publicado quando um plano de treino é ativado/publicado para o atleta.
 */
public record TrainingPlanPublishedEvent(UUID trainingPlanId, UUID athleteId, String message) {
}
