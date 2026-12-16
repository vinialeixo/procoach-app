package com.fitness.procoach.nutrition.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;

/**
 * DTO de entrada para pré-validação read-only de warnings nutricionais (T-112 / #254).
 */
@Schema(description = "Dados para pré-validar avisos nutricionais no backend (fonte única de verdade).")
public record EvaluateDietWarningsRequest(
        @Schema(description = "Identificador opcional do atleta (usa peso, TMB e GET da avaliação mais recente)")
        UUID athleteId,
        @Schema(description = "Calorias diárias (kcal)", example = "1800.0")
        @NotNull(message = "calories é obrigatório") @PositiveOrZero(message = "calories deve ser >= 0") Double calories,
        @Schema(description = "Proteína diária (g)", example = "160.0")
        @NotNull(message = "protein é obrigatório") @PositiveOrZero(message = "protein deve ser >= 0") Double protein,
        @Schema(description = "Carboidratos diários (g)", example = "180.0")
        @NotNull(message = "carbohydrates é obrigatório") @PositiveOrZero(message = "carbohydrates deve ser >= 0") Double carbohydrates,
        @Schema(description = "Gorduras diárias (g)", example = "50.0")
        @NotNull(message = "fat é obrigatório") @PositiveOrZero(message = "fat deve ser >= 0") Double fat,
        @Schema(description = "Fibras diárias opcionais (g)", example = "20.0")
        @PositiveOrZero(message = "fiberG deve ser >= 0") Double fiberG,
        @Schema(description = "Peso opcional em kg (sobrepõe avaliação se informado)", example = "75.0")
        @Positive(message = "weightKg deve ser positivo") Double weightKg,
        @Schema(description = "TMB opcional em kcal/dia (sobrepõe avaliação se informada)", example = "1750.0")
        @Positive(message = "tmbKcal deve ser positivo") Double tmbKcal,
        @Schema(description = "GET opcional em kcal/dia (sobrepõe avaliação se informado)", example = "2300.0")
        @Positive(message = "getKcal deve ser positivo") Double getKcal) {
}
