package com.fitness.procoach.training.domain.model;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

public class ExercisePrescription {

	private final UUID id;

	private final UUID exerciseId;

	private final String exerciseName;

	private final boolean customExercise;

	private final int orderIndex;

	private final int sets;

	private final int repetitions;

	private final Integer repsMin;

	private final Integer repsMax;

	private final String tempo;

	private final TrainingTechnique technique;

	private final BigDecimal load;

	private final IntensityType intensityType;

	private final BigDecimal intensityValue;

	private final int restSeconds;

	private final String notes;

	public ExercisePrescription(UUID id, UUID exerciseId, String exerciseName, boolean customExercise, int orderIndex,
			int sets, int repetitions, BigDecimal load, IntensityType intensityType, BigDecimal intensityValue,
			int restSeconds, String notes) {
		this(id, exerciseId, exerciseName, customExercise, orderIndex, sets, repetitions, null, null, null, null, load,
				intensityType, intensityValue, restSeconds, notes);
	}

	public ExercisePrescription(UUID id, UUID exerciseId, String exerciseName, boolean customExercise, int orderIndex,
			int sets, int repetitions, Integer repsMin, Integer repsMax, String tempo, TrainingTechnique technique,
			BigDecimal load, IntensityType intensityType, BigDecimal intensityValue, int restSeconds, String notes) {
		this.id = Objects.requireNonNull(id, "id must not be null");
		this.exerciseId = exerciseId;
		this.exerciseName = requireText(exerciseName, "exerciseName");
		this.customExercise = customExercise;
		this.orderIndex = orderIndex;
		this.sets = requirePositive(sets, "sets");
		validateRepRange(repsMin, repsMax);
		this.repsMin = repsMin;
		this.repsMax = repsMax;
		int resolvedReps = (repetitions <= 0 && repsMin != null) ? repsMin : repetitions;
		this.repetitions = requirePositive(resolvedReps, "repetitions");
		this.tempo = normalizeTempo(tempo);
		this.technique = technique;
		this.load = requireNonNegativeOrNull(load, "load");
		this.intensityType = Objects.requireNonNull(intensityType, "intensityType must not be null");
		this.intensityValue = validateIntensityValue(intensityType, intensityValue);
		this.restSeconds = requirePositive(restSeconds, "restSeconds");
		this.notes = notes;
	}

	public static ExercisePrescription create(UUID exerciseId, String exerciseName, boolean customExercise,
			int orderIndex, int sets, int repetitions, BigDecimal load, IntensityType intensityType,
			BigDecimal intensityValue, int restSeconds, String notes) {
		return create(exerciseId, exerciseName, customExercise, orderIndex, sets, repetitions, null, null, null, null,
				load, intensityType, intensityValue, restSeconds, notes);
	}

	public static ExercisePrescription create(UUID exerciseId, String exerciseName, boolean customExercise,
			int orderIndex, int sets, int repetitions, Integer repsMin, Integer repsMax, String tempo,
			TrainingTechnique technique, BigDecimal load, IntensityType intensityType, BigDecimal intensityValue,
			int restSeconds, String notes) {
		return new ExercisePrescription(UUID.randomUUID(), exerciseId, exerciseName, customExercise, orderIndex, sets,
				repetitions, repsMin, repsMax, tempo, technique, load, intensityType, intensityValue, restSeconds,
				notes);
	}

	private static void validateRepRange(Integer repsMin, Integer repsMax) {
		if (repsMin == null && repsMax == null) {
			return;
		}
		if (repsMin == null || repsMax == null) {
			throw new IllegalArgumentException("repsMin and repsMax must both be provided when specifying a rep range");
		}
		if (repsMin <= 0) {
			throw new IllegalArgumentException("repsMin must be a positive number, got: " + repsMin);
		}
		if (repsMax < repsMin) {
			throw new IllegalArgumentException(
					"repsMax must be greater than or equal to repsMin, got: " + repsMin + "-" + repsMax);
		}
	}

	private static String normalizeTempo(String tempo) {
		if (tempo == null || tempo.isBlank()) {
			return null;
		}
		String trimmed = tempo.trim();
		if (trimmed.length() > 20) {
			throw new IllegalArgumentException("tempo must be at most 20 characters, got: " + trimmed.length());
		}
		return trimmed;
	}

	private static int requirePositive(int value, String field) {
		if (value <= 0) {
			throw new IllegalArgumentException(field + " must be a positive number, got: " + value);
		}
		return value;
	}

	private static BigDecimal requireNonNegativeOrNull(BigDecimal value, String field) {
		if (value != null && value.signum() < 0) {
			throw new IllegalArgumentException(field + " must not be negative, got: " + value);
		}
		return value;
	}

	private static BigDecimal validateIntensityValue(IntensityType intensityType, BigDecimal value) {
		if (value == null) {
			return null;
		}
		if (intensityType == IntensityType.RIR) {
			if (value.signum() < 0) {
				throw new IllegalArgumentException("intensityValue must not be negative for RIR, got: " + value);
			}
			return value;
		}
		if (value.signum() <= 0) {
			throw new IllegalArgumentException("intensityValue must be a positive number, got: " + value);
		}
		return value;
	}

	private static String requireText(String value, String field) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(field + " must not be blank");
		}
		return value;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getExerciseId() {
		return this.exerciseId;
	}

	public String getExerciseName() {
		return this.exerciseName;
	}

	public boolean isCustomExercise() {
		return this.customExercise;
	}

	public int getOrderIndex() {
		return this.orderIndex;
	}

	public int getSets() {
		return this.sets;
	}

	public int getRepetitions() {
		return this.repetitions;
	}

	public Integer getRepsMin() {
		return this.repsMin;
	}

	public Integer getRepsMax() {
		return this.repsMax;
	}

	public String getTempo() {
		return this.tempo;
	}

	public TrainingTechnique getTechnique() {
		return this.technique;
	}

	public BigDecimal getLoad() {
		return this.load;
	}

	public IntensityType getIntensityType() {
		return this.intensityType;
	}

	public BigDecimal getIntensityValue() {
		return this.intensityValue;
	}

	public int getRestSeconds() {
		return this.restSeconds;
	}

	public String getNotes() {
		return this.notes;
	}

}
