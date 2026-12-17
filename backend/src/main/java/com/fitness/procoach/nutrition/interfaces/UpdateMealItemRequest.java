package com.fitness.procoach.nutrition.interfaces;

import com.fitness.procoach.nutrition.domain.QuantityUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * DTO de entrada para editar um item existente em uma refeição de dieta em rascunho (T-112 / #254 / T-122).
 */
@Schema(description = "Dados para atualizar quantidade, unidade, medida caseira, preparo e snapshot de macros de um item em rascunho.")
public record UpdateMealItemRequest(
        @Schema(description = "Quantidade em gramas (peso cru / como comprado). Opcional se quantityUnit + quantityValue forem informados.", example = "150.0")
        @Positive(message = "quantityG deve ser positivo") Double quantityG,
        @Schema(description = "Unidade de medida da prescrição", example = "UNIT")
        QuantityUnit quantityUnit,
        @Schema(description = "Quantidade na unidade informada", example = "3.0")
        @Positive(message = "quantityValue deve ser positivo") Double quantityValue,
        @Schema(description = "Peso cozido estimado em gramas (informativo — decisão #252 Opção 2)", example = "135.0")
        @Positive(message = "estimatedCookedWeightG deve ser positivo") Double estimatedCookedWeightG,
        @Schema(description = "Medida caseira (ex.: 3 unidades)", example = "3 unidades") String householdMeasure,
        @Schema(description = "Modo de preparo (informativo)", example = "mexido") String preparation,
        @Schema(description = "Calorias (snapshot atualizado; calculado do catálogo se omitido)", example = "214.5")
        @PositiveOrZero(message = "calories deve ser >= 0") Double calories,
        @Schema(description = "Proteína em gramas (snapshot atualizado; calculado do catálogo se omitido)", example = "19.5")
        @PositiveOrZero(message = "protein deve ser >= 0") Double protein,
        @Schema(description = "Carboidratos em gramas (snapshot atualizado; calculado do catálogo se omitido)", example = "2.4")
        @PositiveOrZero(message = "carbohydrates deve ser >= 0") Double carbohydrates,
        @Schema(description = "Gorduras em gramas (snapshot atualizado; calculado do catálogo se omitido)", example = "14.25")
        @PositiveOrZero(message = "fat deve ser >= 0") Double fat) {
}
