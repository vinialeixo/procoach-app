package com.fitness.procoach.nutrition.domain;

import java.util.UUID;

/**
 * Exceção de domínio lançada quando uma refeição não é encontrada na dieta.
 */
public class MealNotFoundException extends IllegalArgumentException {

    public MealNotFoundException(UUID mealId) {
        super("Meal not found: " + mealId);
    }
}
