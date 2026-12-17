package com.fitness.procoach.training.domain.model;

import java.util.Objects;

/**
 * Microciclo semanal vinculado a uma periodizacao (T-119).
 */
public record Microcycle(int weekNumber, MicrocycleType type, String notes) {

	public Microcycle {
		if (weekNumber < 1) {
			throw new IllegalArgumentException("weekNumber must be >= 1, got: " + weekNumber);
		}
		Objects.requireNonNull(type, "type must not be null");
	}
}
