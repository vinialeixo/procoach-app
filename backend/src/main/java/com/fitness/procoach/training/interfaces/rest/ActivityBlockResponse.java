package com.fitness.procoach.training.interfaces.rest;

import java.math.BigDecimal;
import java.util.UUID;

import com.fitness.procoach.training.domain.model.ActivityBlock;
import com.fitness.procoach.training.domain.model.ActivityBlockType;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Bloco não-resistido (CARDIO ou STRETCHING) vinculado a uma sessão de treino (T-120).")
public record ActivityBlockResponse(
		@Schema(description = "Identificador do bloco") UUID id,
		@Schema(description = "Tipo do bloco: CARDIO ou STRETCHING", example = "CARDIO") ActivityBlockType type,
		@Schema(description = "Descrição da atividade", example = "Esteira inclinação 8%") String description,
		@Schema(description = "Duração em segundos", example = "1800") int durationSeconds,
		@Schema(description = "MET utilizado no cálculo energético", example = "6.5") BigDecimal met,
		@Schema(description = "Posição na ordem da sessão", example = "0") int orderIndex) {

	public static ActivityBlockResponse from(ActivityBlock block) {
		return new ActivityBlockResponse(block.getId(), block.getType(), block.getDescription(),
				block.getDurationSeconds(), block.getMet(), block.getOrderIndex());
	}

}
