package com.fitness.procoach.nutrition.domain;

import java.util.UUID;

/**
 * Exceção de domínio lançada quando um item não é encontrado na refeição.
 */
public class MealItemNotFoundException extends IllegalArgumentException {

    public MealItemNotFoundException(UUID itemId) {
        super("MealItem not found: " + itemId);
    }
}
