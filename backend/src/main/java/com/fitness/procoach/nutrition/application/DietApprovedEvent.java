package com.fitness.procoach.nutrition.application;

import java.util.UUID;

/**
 * Evento publicado quando uma dieta é aprovada e passa a ficar visível para o atleta.
 */
public record DietApprovedEvent(UUID dietId, UUID athleteId, int version) {
}
