package com.fitness.procoach.training.interfaces.rest;

import java.util.List;

import com.fitness.procoach.training.domain.model.SplitMuscleGroup;
import com.fitness.procoach.training.domain.model.WeeklySplit;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "Divisao muscular de um dia da semana na periodizacao (T-119).")
public record WeeklySplitDto(
		@Schema(description = "Dia da semana (1 = segunda-feira, 7 = domingo)", example = "1")
		@Min(value = 1, message = "dayOfWeek deve estar entre 1 e 7")
		@Max(value = 7, message = "dayOfWeek deve estar entre 1 e 7") int dayOfWeek,
		@Schema(description = "Rotulo opcional do treino do dia", example = "Treino A - Inferiores")
		String label,
		@Schema(description = "Grupos musculares trabalhados no dia (inclui GLUTEO_MAXIMO e GLUTEO_MEDIO)")
		List<SplitMuscleGroup> muscleGroups,
		@Schema(description = "true quando o dia e de descanso", example = "false")
		boolean restDay) {

	public WeeklySplit toDomain() {
		return new WeeklySplit(this.dayOfWeek, this.label, this.muscleGroups, this.restDay);
	}

	public static WeeklySplitDto from(WeeklySplit ws) {
		return new WeeklySplitDto(ws.dayOfWeek(), ws.label(), ws.muscleGroups(), ws.restDay());
	}

}
