package com.fitness.procoach.training.domain.model;

import java.util.List;

/**
 * Divisao muscular de um dia da semana (1 = Segunda .. 7 = Domingo) no esquema semanal
 * da periodizacao (T-119).
 */
public record WeeklySplit(int dayOfWeek, String label, List<SplitMuscleGroup> muscleGroups, boolean restDay) {

	public WeeklySplit {
		if (dayOfWeek < 1 || dayOfWeek > 7) {
			throw new IllegalArgumentException("dayOfWeek must be between 1 and 7, got: " + dayOfWeek);
		}
		muscleGroups = muscleGroups == null ? List.of() : List.copyOf(muscleGroups);
		if (restDay && !muscleGroups.isEmpty()) {
			throw new IllegalArgumentException("restDay cannot have muscleGroups assigned");
		}
	}
}
