package com.fitness.procoach.training.interfaces.rest;

import java.math.BigDecimal;

import com.fitness.procoach.training.domain.model.ActivityBlockType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Bloco não-resistido (CARDIO ou STRETCHING) a ser adicionado a uma sessão de treino (T-120).")
public record ActivityBlockRequest(
		@Schema(description = "Tipo do bloco: CARDIO ou STRETCHING", example = "CARDIO")
		@NotNull(message = "type é obrigatório") ActivityBlockType type,
		@Schema(description = "Descrição da atividade (ex.: Esteira inclinação 8%, Alongamento posterior)",
				example = "Esteira inclinação 8% ritmo moderado")
		@NotBlank(message = "description é obrigatório") String description,
		@Schema(description = "Duração em segundos (obrigatório se durationMinutes não for informado)", example = "1800")
		Integer durationSeconds,
		@Schema(description = "Duração em minutos (atalho opcional quando durationSeconds não é informado)", example = "30")
		Integer durationMinutes,
		@Schema(description = "MET da atividade (opcional; usa padrão da modalidade quando omitido: CARDIO=4.0, STRETCHING=2.5)",
				example = "6.5")
		@DecimalMin(value = "0.01", message = "met deve ser maior que zero") BigDecimal met,
		@Schema(description = "Posição do bloco na ordem da sessão", example = "0")
		Integer orderIndex) {

	public int resolvedDurationSeconds() {
		if (this.durationSeconds != null) {
			return this.durationSeconds;
		}
		if (this.durationMinutes != null) {
			return this.durationMinutes * 60;
		}
		throw new IllegalArgumentException("durationSeconds or durationMinutes must be provided");
	}

	public int resolvedOrderIndex() {
		return this.orderIndex != null ? this.orderIndex : 0;
	}

}
