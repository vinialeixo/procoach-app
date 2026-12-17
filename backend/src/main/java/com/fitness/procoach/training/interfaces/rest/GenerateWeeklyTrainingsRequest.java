package com.fitness.procoach.training.interfaces.rest;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;

@Schema(description = "Parametros opcionais para geracao automatica de semanas a partir das sessoes-template (T-119).")
public record GenerateWeeklyTrainingsRequest(
		@Schema(description = "Semana inicial (>= 1; padrao: 1)", example = "1")
		@Min(value = 1, message = "fromWeek deve ser >= 1") Integer fromWeek,
		@Schema(description = "Semana final (>= fromWeek; padrao: total de semanas da periodizacao)", example = "4")
		@Min(value = 1, message = "toWeek deve ser >= 1") Integer toWeek) {
}
