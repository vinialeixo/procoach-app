package com.fitness.procoach.nutrition.interfaces;

import com.fitness.procoach.nutrition.domain.FoodKind;
import com.fitness.procoach.nutrition.domain.FoodSource;
import com.fitness.procoach.nutrition.domain.FoodState;
import com.fitness.procoach.nutrition.domain.QuantityUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * DTO de entrada para adicionar um item a uma refeição (T-085 / T-122).
 */
@Schema(description = "Dados para adicionar um item de alimento a uma refeição.")
public record AddMealItemRequest(
        @Schema(description = "Referência ao catálogo de alimentos (UUID do Food ou código TACO/USDA)", example = "taco:ovo-de-galinha-inteiro") String foodId,
        @Schema(description = "Nome do alimento", example = "Ovo, de galinha, inteiro")
        @NotBlank(message = "name é obrigatório") @Size(max = 200, message = "name deve ter no máximo 200 caracteres") String name,
        @Schema(description = "Origem do alimento", example = "TACO")
        @NotNull(message = "source é obrigatório") FoodSource source,
        @Schema(description = "Tipo do item (FOOD ou SUPPLEMENT_CALORIC)", example = "FOOD")
        @NotNull(message = "kind é obrigatório") FoodKind kind,
        @Schema(description = "Estado do alimento (RAW ou AS_SERVED — decisão #252 mantém RAW no domínio)", example = "RAW")
        @NotNull(message = "state é obrigatório") FoodState state,
        @Schema(description = "Quantidade em gramas (peso cru / como comprado). Opcional se quantityUnit + quantityValue forem informados.", example = "100.0")
        @Positive(message = "quantityG deve ser positivo") Double quantityG,
        @Schema(description = "Unidade de medida da prescrição (GRAM, UNIT, ML, TABLESPOON, TEASPOON, CUP, SLICE, SCOOP)", example = "UNIT")
        QuantityUnit quantityUnit,
        @Schema(description = "Quantidade na unidade informada (ex.: 2 para 2 unidades)", example = "2.0")
        @Positive(message = "quantityValue deve ser positivo") Double quantityValue,
        @Schema(description = "Grupo alimentar (snapshot; se omitido, herdado de Food.category)", example = "Ovos e derivados")
        @Size(max = 120, message = "foodGroup deve ter no máximo 120 caracteres") String foodGroup,
        @Schema(description = "Peso cozido estimado em gramas (informativo — decisão #252 Opção 2)", example = "90.0")
        @Positive(message = "estimatedCookedWeightG deve ser positivo") Double estimatedCookedWeightG,
        @Schema(description = "Medida caseira (ex.: 2 unidades)", example = "2 unidades") String householdMeasure,
        @Schema(description = "Modo de preparo (informativo)", example = "cozido") String preparation,
        @Schema(description = "Calorias (snapshot; calculado do catálogo se omitido)", example = "143.0")
        @PositiveOrZero(message = "calories deve ser >= 0") Double calories,
        @Schema(description = "Proteína em gramas (snapshot; calculado do catálogo se omitido)", example = "13.0")
        @PositiveOrZero(message = "protein deve ser >= 0") Double protein,
        @Schema(description = "Carboidratos em gramas (snapshot; calculado do catálogo se omitido)", example = "1.6")
        @PositiveOrZero(message = "carbohydrates deve ser >= 0") Double carbohydrates,
        @Schema(description = "Gorduras em gramas (snapshot; calculado do catálogo se omitido)", example = "9.5")
        @PositiveOrZero(message = "fat deve ser >= 0") Double fat) {
}