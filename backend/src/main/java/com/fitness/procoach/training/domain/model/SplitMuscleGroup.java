package com.fitness.procoach.training.domain.model;

/**
 * Grupos musculares e focos usados no {@link WeeklySplit} da periodizacao (T-119).
 * Mantido no dominio de {@code training} para preservar as fronteiras do Spring Modulith.
 */
public enum SplitMuscleGroup {
	PEITO,
	COSTAS,
	OMBROS,
	BICEPS,
	TRICEPS,
	ANTEBRACO,
	QUADRICEPS,
	POSTERIOR_DE_COXA,
	GLUTEOS,
	GLUTEO_MAXIMO,
	GLUTEO_MEDIO,
	ADUTORES,
	ABDUTORES,
	PANTURRILHA,
	ABDOMEN,
	LOMBAR,
	TRAPECIO,
	CARDIO,
	ALONGAMENTO
}
