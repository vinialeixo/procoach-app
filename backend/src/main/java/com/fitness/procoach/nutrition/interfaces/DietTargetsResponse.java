package com.fitness.procoach.nutrition.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Metas prescritas de macronutrientes da dieta (T-112 / #254).
 * Separadas dos totais calculados a partir das refeições.
 */
@Schema(description = "Metas diárias prescritas de macronutrientes da dieta (orçamento definido pelo coach).")
public record DietTargetsResponse(
        @Schema(description = "Meta de calorias diárias (kcal)", example = "2500.0") double calories,
        @Schema(description = "Meta de proteína diária (g)", example = "180.0") double protein,
        @Schema(description = "Meta de carboidratos diários (g)", example = "250.0") double carbohydrates,
        @Schema(description = "Meta de gorduras diárias (g)", example = "80.0") double fat) {
}
