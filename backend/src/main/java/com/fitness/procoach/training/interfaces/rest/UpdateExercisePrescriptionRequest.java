package com.fitness.procoach.training.interfaces.rest;

import com.fitness.procoach.training.domain.model.IntensityType;
import com.fitness.procoach.training.domain.model.TrainingTechnique;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Novos valores de uma prescrição de exercício já criada. A posição no treino não muda "
		+ "(use /exercises/reorder) e exercício personalizado mantém o próprio id.")
public record UpdateExercisePrescriptionRequest(
		@Schema(description = "Id do exercício da biblioteca; informe o currentExerciseId para trocar pela versão "
				+ "mais recente (null mantém o atual)", example = "9f1e2d3c-4b5a-4c6d-8e7f-0a1b2c3d4e5f")
		UUID exerciseId,
		@Schema(description = "Nome do exercício", example = "Supino reto com barra")
		@NotBlank(message = "exerciseName é obrigatório") String exerciseName,
		@Schema(description = "Número de séries", example = "5") int sets,
		@Schema(description = "Repetições por série", example = "12") int repetitions,
		@Schema(description = "Limite mínimo da faixa de repetições (opcional, ex.: 12 em 12-15)", example = "12")
		Integer repsMin,
		@Schema(description = "Limite máximo da faixa de repetições (opcional, ex.: 15 em 12-15)", example = "15")
		Integer repsMax,
		@Schema(description = "Cadência de execução (opcional, ex.: 3-0-1-0)", example = "3-0-1-0")
		String tempo,
		@Schema(description = "Técnica avançada opcional (STRAIGHT_SET, DROP_SET, BI_SET, REST_PAUSE, etc.)",
				example = "DROP_SET")
		TrainingTechnique technique,
		@Schema(description = "Carga (kg). Pode ser 0 ou null para exercícios de peso corporal", example = "62.5")
		@DecimalMin(value = "0.0", message = "load não pode ser negativo") BigDecimal load,
		@Schema(description = "Tipo de intensidade: PERCENT_1RM, RPE, RIR ou ABSOLUTE_LOAD", example = "RPE")
		@NotNull(message = "intensityType é obrigatório") IntensityType intensityType,
		@Schema(description = "Valor da intensidade (opcional; RIR aceita 0)", example = "8.5")
		BigDecimal intensityValue,
		@Schema(description = "Descanso entre séries, em segundos", example = "90") int restSeconds,
		@Schema(description = "Observações do coach", example = "Cadência controlada.") String notes) {

	public UpdateExercisePrescriptionRequest(UUID exerciseId, String exerciseName, int sets, int repetitions,
			BigDecimal load, IntensityType intensityType, BigDecimal intensityValue, int restSeconds, String notes) {
		this(exerciseId, exerciseName, sets, repetitions, null, null, null, null, load, intensityType, intensityValue,
				restSeconds, notes);
	}
}
