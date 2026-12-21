package com.fitness.procoach.athlete.interfaces;

import com.fitness.procoach.athlete.domain.Goal;
import com.fitness.procoach.athlete.domain.Sex;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO de entrada para atualização parcial dos dados cadastrais do atleta (PATCH /api/v1/athletes/{id}).
 * Todos os campos são opcionais; apenas os campos informados (não nulos) são atualizados.
 */
@Schema(description = "Dados parciais para atualização cadastral do atleta.")
public record UpdateAthleteRequest(
		@Schema(description = "Nome completo do atleta", example = "Ana Silva")
		@Size(max = 150, message = "name deve ter no máximo 150 caracteres") String name,
		@Schema(description = "Sexo biológico do atleta", example = "FEMALE")
		Sex sex,
		@Schema(description = "Data de nascimento (entre 1900-01-01 e hoje)", example = "1995-04-12")
		@PastOrPresent(message = "birthDate não pode ser futura") LocalDate birthDate,
		@Schema(description = "Altura em centímetros (entre 50 e 300)", example = "165.0")
		@DecimalMin(value = "50.0", message = "height deve estar entre 50 e 300 cm")
		@DecimalMax(value = "300.0", message = "height deve estar entre 50 e 300 cm") BigDecimal height,
		@Schema(description = "Peso em quilogramas", example = "62.5")
		@Positive(message = "weight deve ser positivo") BigDecimal weight,
		@Schema(description = "Objetivo do acompanhamento", example = "HYPERTROPHY")
		Goal goal,
		@Schema(description = "E-mail do atleta", example = "atleta@test.com")
		@jakarta.validation.constraints.Email(message = "email inválido") String email) {

	public UpdateAthleteRequest {
		email = (email == null || email.isBlank()) ? null : email.trim();
	}
}
