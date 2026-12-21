package com.fitness.procoach.training.application;

import java.util.UUID;

/**
 * Evento publicado quando um treino ativo (visível ao atleta) sofre alteração relevante.
 */
public record ActiveTrainingChangedEvent(UUID trainingId, UUID athleteId, String message) {
}
