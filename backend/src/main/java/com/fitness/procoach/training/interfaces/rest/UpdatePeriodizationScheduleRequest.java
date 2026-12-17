package com.fitness.procoach.training.interfaces.rest;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;

@Schema(description = "Atualizacao do esquema semanal (microciclos e/ou weeklySplit) de uma periodizacao (T-119).")
public record UpdatePeriodizationScheduleRequest(
		@Schema(description = "Lista de microciclos por semana (opcional; null mantem os atuais)")
		List<@Valid MicrocycleDto> microcycles,
		@Schema(description = "Lista de divisao muscular por dia da semana (opcional; null mantem os atuais)")
		List<@Valid WeeklySplitDto> weeklySplits) {
}
