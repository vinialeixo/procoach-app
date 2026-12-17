package com.fitness.procoach.training.interfaces.rest;

import com.fitness.procoach.training.domain.model.Microcycle;
import com.fitness.procoach.training.domain.model.MicrocycleType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Microciclo semanal de uma periodizacao (T-119).")
public record MicrocycleDto(
		@Schema(description = "Numero da semana (>= 1)", example = "1")
		@Min(value = 1, message = "weekNumber deve ser >= 1") int weekNumber,
		@Schema(description = "Tipo do microciclo (BASE, SHOCK, DELOAD, REGENERATIVE)", example = "BASE")
		@NotNull(message = "type é obrigatório") MicrocycleType type,
		@Schema(description = "Observacoes opcionais do microciclo", example = "Semana de adaptacao")
		String notes) {

	public Microcycle toDomain() {
		return new Microcycle(this.weekNumber, this.type, this.notes);
	}

	public static MicrocycleDto from(Microcycle m) {
		return new MicrocycleDto(m.weekNumber(), m.type(), m.notes());
	}

}
