package com.fitness.procoach.nutrition.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Item de uma refeição dentro de uma dieta versionada (T-085).
 *
 * <p>Regras inegociáveis aplicadas aqui:
 * <ul>
 *   <li>Macros são <b>snapshot</b> no momento da prescrição: mudança no catálogo não altera dietas já criadas.</li>
 *   <li>Referência ao catálogo (foodId) é opcional para alimentos CUSTOM, obrigatória para TACO/USDA.</li>
 *   <li>quantityG é sempre o peso cru / como comprado (RAW) ou como consumido (AS_SERVED).</li>
 * </ul>
 *
 * <p>Framework-agnostic: nenhuma anotação Spring/JPA.
 */
public class MealItem {

    private final MealItemId id;
    private final String foodId;
    private final String name;
    private final FoodSource source;
    private final FoodKind kind;
    private final FoodState state;
    private final double quantityG;
    private final QuantityUnit quantityUnit;
    private final double quantityValue;
    private final String foodGroup;
    private final Double estimatedCookedWeightG;
    private final String householdMeasure;
    private final String preparation;
    private final Macronutrients macrosSnapshot;

    private MealItem(MealItemId id, String foodId, String name, FoodSource source,
                     FoodKind kind, FoodState state, double quantityG,
                     QuantityUnit quantityUnit, double quantityValue,
                     String foodGroup, Double estimatedCookedWeightG,
                     String householdMeasure, String preparation,
                     Macronutrients macrosSnapshot) {
        this.id = Objects.requireNonNull(id, "id");
        this.foodId = foodId; // pode ser null para CUSTOM criado inline
        this.name = Objects.requireNonNull(name, "name");
        this.source = Objects.requireNonNull(source, "source");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.state = Objects.requireNonNull(state, "state");
        if (quantityG <= 0) {
            throw new IllegalArgumentException("quantityG must be positive");
        }
        this.quantityG = quantityG;
        this.quantityUnit = quantityUnit != null ? quantityUnit : QuantityUnit.GRAM;
        if (quantityValue <= 0) {
            throw new IllegalArgumentException("quantityValue must be positive");
        }
        this.quantityValue = quantityValue;
        this.foodGroup = foodGroup == null || foodGroup.isBlank() ? null : foodGroup.trim();
        if (estimatedCookedWeightG != null && estimatedCookedWeightG <= 0) {
            throw new IllegalArgumentException("estimatedCookedWeightG must be positive when informed");
        }
        this.estimatedCookedWeightG = estimatedCookedWeightG;
        this.householdMeasure = householdMeasure; // opcional
        this.preparation = preparation; // opcional
        this.macrosSnapshot = Objects.requireNonNull(macrosSnapshot, "macrosSnapshot");
    }

    /**
     * Cria um novo item de refeição (retrocompatível: assume {@link QuantityUnit#GRAM}).
     */
    public static MealItem create(String foodId, String name, FoodSource source,
                                  FoodKind kind, FoodState state, double quantityG,
                                  String householdMeasure, String preparation,
                                  Macronutrients macrosSnapshot) {
        return create(foodId, name, source, kind, state, quantityG,
                QuantityUnit.GRAM, quantityG, null, null,
                householdMeasure, preparation, macrosSnapshot);
    }

    /**
     * Cria um novo item de refeição com unidade de medida, snapshot de grupo alimentar
     * e peso cozido estimado opcional (T-122 / #264 / decisão #252 Opção 2).
     */
    public static MealItem create(String foodId, String name, FoodSource source,
                                  FoodKind kind, FoodState state, double quantityG,
                                  QuantityUnit quantityUnit, double quantityValue,
                                  String foodGroup, Double estimatedCookedWeightG,
                                  String householdMeasure, String preparation,
                                  Macronutrients macrosSnapshot) {
        return new MealItem(MealItemId.random(), foodId, name, source, kind, state,
                quantityG, quantityUnit, quantityValue, foodGroup, estimatedCookedWeightG,
                householdMeasure, preparation, macrosSnapshot);
    }

    /**
     * Reconstrói a partir do estado persistido (retrocompatível).
     */
    public static MealItem reconstitute(MealItemId id, String foodId, String name,
                                        FoodSource source, FoodKind kind, FoodState state,
                                        double quantityG, String householdMeasure,
                                        String preparation, Macronutrients macrosSnapshot) {
        return reconstitute(id, foodId, name, source, kind, state, quantityG,
                QuantityUnit.GRAM, quantityG, null, null,
                householdMeasure, preparation, macrosSnapshot);
    }

    /**
     * Reconstrói a partir do estado persistido (uso exclusivo da infraestrutura).
     */
    public static MealItem reconstitute(MealItemId id, String foodId, String name,
                                        FoodSource source, FoodKind kind, FoodState state,
                                        double quantityG, QuantityUnit quantityUnit,
                                        double quantityValue, String foodGroup,
                                        Double estimatedCookedWeightG, String householdMeasure,
                                        String preparation, Macronutrients macrosSnapshot) {
        return new MealItem(id, foodId, name, source, kind, state, quantityG,
                quantityUnit, quantityValue, foodGroup, estimatedCookedWeightG,
                householdMeasure, preparation, macrosSnapshot);
    }

    /**
     * Retorna uma nova instância deste item com quantidade, medida caseira,
     * modo de preparo e snapshot de macros atualizados (T-112 / #254),
     * preservando identidade e metadados do alimento.
     */
    public MealItem update(double quantityG, String householdMeasure, String preparation,
                           Macronutrients macrosSnapshot) {
        return update(quantityG, QuantityUnit.GRAM, quantityG, this.estimatedCookedWeightG,
                householdMeasure, preparation, macrosSnapshot);
    }

    /**
     * Atualiza quantidade (em gramas e unidade), peso cozido estimado, medida caseira,
     * modo de preparo e snapshot de macros preservando identidade e snapshot de grupo alimentar (T-122).
     */
    public MealItem update(double quantityG, QuantityUnit quantityUnit, double quantityValue,
                           Double estimatedCookedWeightG, String householdMeasure,
                           String preparation, Macronutrients macrosSnapshot) {
        return new MealItem(this.id, this.foodId, this.name, this.source, this.kind, this.state,
                quantityG, quantityUnit, quantityValue, this.foodGroup, estimatedCookedWeightG,
                householdMeasure, preparation, macrosSnapshot);
    }

    /**
     * Cria uma cópia deste item com novo {@link MealItemId} (usado ao duplicar refeição ou versionar dieta).
     */
    public MealItem copyWithNewId() {
        return new MealItem(MealItemId.random(), this.foodId, this.name, this.source, this.kind,
                this.state, this.quantityG, this.quantityUnit, this.quantityValue, this.foodGroup,
                this.estimatedCookedWeightG, this.householdMeasure, this.preparation, this.macrosSnapshot);
    }

    public MealItemId id() {
        return id;
    }

    public String foodId() {
        return foodId;
    }

    public String name() {
        return name;
    }

    public FoodSource source() {
        return source;
    }

    public FoodKind kind() {
        return kind;
    }

    public FoodState state() {
        return state;
    }

    public double quantityG() {
        return quantityG;
    }

    public QuantityUnit quantityUnit() {
        return quantityUnit;
    }

    public double quantityValue() {
        return quantityValue;
    }

    public String foodGroup() {
        return foodGroup;
    }

    public Double estimatedCookedWeightG() {
        return estimatedCookedWeightG;
    }

    public String householdMeasure() {
        return householdMeasure;
    }

    public String preparation() {
        return preparation;
    }

    public Macronutrients macrosSnapshot() {
        return macrosSnapshot;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MealItem that)) return false;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "MealItem[id=" + id + ", name=" + name + ", quantityG=" + quantityG
                + ", macros=" + macrosSnapshot + "]";
    }
}