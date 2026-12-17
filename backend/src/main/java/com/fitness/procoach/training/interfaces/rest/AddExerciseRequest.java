package com.fitness.procoach.training.interfaces.rest;

import java.math.BigDecimal;
import java.util.UUID;

import com.fitness.procoach.training.domain.model.IntensityType;
import com.fitness.procoach.training.domain.model.TrainingTechnique;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Prescrição de um exercício para um treino (séries, repetições, carga, intensidade e descanso).")
public record AddExerciseRequest(
		@Schema(description = "Identificador do exercício da biblioteca (null quando customExercise=true)",
				example = "3a4b5c6d-7e8f-4a9b-0c1d-2e3f4a5b6c7d")
		UUID exerciseId,
		@Schema(description = "Nome do exercício (obrigatório quando customExercise=true)",
				example = "Supino reto com barra")
		String exerciseName,
		@Schema(description = "true quando é um exercício personalizado do coach, fora da biblioteca",
				example = "false")
		boolean customExercise,
		@Schema(description = "Posição do exercício na ordem de execução do treino", example = "1")
		int orderIndex,
		@Schema(description = "Número de séries", example = "4")
		int sets,
		@Schema(description = "Repetições por série", example = "10")
		int repetitions,
		@Schema(description = "Limite mínimo da faixa de repetições (opcional, ex.: 12 em 12-15)", example = "12")
		Integer repsMin,
		@Schema(description = "Limite máximo da faixa de repetições (opcional, ex.: 15 em 12-15)", example = "15")
		Integer repsMax,
		@Schema(description = "Cadência de execução (opcional, ex.: 3-0-1-0)", example = "3-0-1-0")
		String tempo,
		@Schema(description = "Técnica avançada opcional (STRAIGHT_SET, DROP_SET, BI_SET, REST_PAUSE, etc.)",
				example = "DROP_SET")
		TrainingTechnique technique,
		@Schema(description = "Carga utilizada (kg). Pode ser 0 ou null para exercícios de peso corporal", example = "60.0")
		@DecimalMin(value = "0.0", message = "load não pode ser negativo") BigDecimal load,
		@Schema(description = "Tipo de intensidade: PERCENT_1RM, RPE, RIR ou ABSOLUTE_LOAD", example = "RPE")
		@NotNull(message = "intensityType é obrigatório") IntensityType intensityType,
		@Schema(description = "Valor da intensidade (opcional; conforme o tipo: %1RM, RPE, RIR >= 0 ou carga absoluta)",
				example = "8.0")
		BigDecimal intensityValue,
		@Schema(description = "Descanso entre séries, em segundos", example = "90")
		int restSeconds,
		@Schema(description = "Observações do coach sobre a prescrição",
				example = "Cadência controlada na fase excêntrica.")
		String notes) {

	public AddExerciseRequest(UUID exerciseId, String exerciseName, boolean customExercise, int orderIndex, int sets,
			int repetitions, BigDecimal load, IntensityType intensityType, BigDecimal intensityValue, int restSeconds,
			String notes) {
		this(exerciseId, exerciseName, customExercise, orderIndex, sets, repetitions, null, null, null, null, load,
				intensityType, intensityValue, restSeconds, notes);
	}
}
