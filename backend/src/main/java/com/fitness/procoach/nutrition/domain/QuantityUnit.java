package com.fitness.procoach.nutrition.domain;

/**
 * Unidade de medida informada na prescrição de um {@link MealItem} (T-122 / #264).
 *
 * <p>O domínio sempre normaliza a prescrição para {@code quantityG} (peso cru {@code RAW} ou
 * como servido {@code AS_SERVED}, conforme decisão #252 — Opção 2) usando o peso de medida
 * caseira do catálogo ({@code Food.householdMeasureGrams}) quando aplicável ou o fator padrão
 * da unidade.</p>
 */
public enum QuantityUnit {
    GRAM(1.0),
    ML(1.0),
    UNIT(null),
    TABLESPOON(15.0),
    TEASPOON(5.0),
    CUP(240.0),
    SLICE(null),
    SCOOP(null);

    private final Double defaultGramsPerUnit;

    QuantityUnit(Double defaultGramsPerUnit) {
        this.defaultGramsPerUnit = defaultGramsPerUnit;
    }

    /**
     * Converte {@code quantityValue} nesta unidade para gramas ({@code quantityG}).
     *
     * @param quantityValue         quantidade positiva na unidade informada
     * @param householdMeasureGrams gramas por unidade/medida caseira vindas do catálogo (opcional)
     * @return quantidade equivalente em gramas
     * @throws IllegalArgumentException se a unidade depender do catálogo e {@code householdMeasureGrams} não estiver disponível
     */
    public double toGrams(double quantityValue, Double householdMeasureGrams) {
        if (quantityValue <= 0) {
            throw new IllegalArgumentException("quantityValue must be positive");
        }
        if (this == GRAM) {
            return quantityValue;
        }
        if (householdMeasureGrams != null && householdMeasureGrams > 0
                && (this == UNIT || this == SLICE || this == SCOOP
                || this == TABLESPOON || this == TEASPOON || this == CUP)) {
            return quantityValue * householdMeasureGrams;
        }
        if (defaultGramsPerUnit != null) {
            return quantityValue * defaultGramsPerUnit;
        }
        throw new IllegalArgumentException(
                "Cannot convert unit " + this.name()
                        + " to grams without Food.householdMeasureGrams or explicit quantityG");
    }
}
