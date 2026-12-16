package com.fitness.procoach.nutrition.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * DTO de entrada para editar um item existente em uma refeição de dieta em rascunho (T-112 / #254).
 */
@Schema(description = "Dados para atualizar quantidade, medida caseira, preparo e snapshot de macros de um item em rascunho.")
public record UpdateMealItemRequest(
        @Schema(description = "Quantidade em gramas (peso cru / como comprado)", example = "150.0")
        @NotNull(message = "quantityG é obrigatório") @Positive(message = "quantityG deve ser positivo") Double quantityG,
        @Schema(description = "Medida caseira (ex.: 3 unidades)", example = "3 unidades") String householdMeasure,
        @Schema(description = "Modo de preparo (informativo)", example = "mexido") String preparation,
        @Schema(description = "Calorias (snapshot atualizado)", example = "214.5")
        @NotNull(message = "calories é obrigatório") @PositiveOrZero(message = "calories deve ser >= 0") Double calories,
        @Schema(description = "Proteína em gramas (snapshot atualizado)", example = "19.5")
        @NotNull(message = "protein é obrigatório") @PositiveOrZero(message = "protein deve ser >= 0") Double protein,
        @Schema(description = "Carboidratos em gramas (snapshot atualizado)", example = "2.4")
        @NotNull(message = "carbohydrates é obrigatório") @PositiveOrZero(message = "carbohydrates deve ser >= 0") Double carbohydrates,
        @Schema(description = "Gorduras em gramas (snapshot atualizado)", example = "14.25")
        @NotNull(message = "fat é obrigatório") @PositiveOrZero(message = "fat deve ser >= 0") Double fat) {
}
