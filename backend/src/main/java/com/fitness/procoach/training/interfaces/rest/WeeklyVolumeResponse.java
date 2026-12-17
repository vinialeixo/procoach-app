package com.fitness.procoach.training.interfaces.rest;

import java.util.Map;
import java.util.UUID;

import com.fitness.procoach.training.application.TrainingQueryService;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Resumo de volume semanal por grupo muscular (séries efetivas/semana) de uma versão do plano (T-120).")
public record WeeklyVolumeResponse(
		@Schema(description = "Identificador da versão do plano") UUID planId,
		@Schema(description = "Semana analisada (0 quando baseado em sessões-template)", example = "1") Integer weekNumber,
		@Schema(description = "Quantidade de sessões consideradas na semana", example = "4") int sessionCount,
		@Schema(description = "Total de séries efetivas na semana", example = "64") int totalEffectiveSets,
		@Schema(description = "Séries efetivas semanais agrupadas por grupo muscular") Map<String, Integer> setsByMuscleGroup) {

	public static WeeklyVolumeResponse from(TrainingQueryService.WeeklyVolumeSummary summary) {
		return new WeeklyVolumeResponse(summary.planId(), summary.weekNumber(), summary.sessionCount(),
				summary.totalEffectiveSets(), summary.setsByMuscleGroup());
	}

}
