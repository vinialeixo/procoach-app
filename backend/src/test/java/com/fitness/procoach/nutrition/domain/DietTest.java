package com.fitness.procoach.nutrition.domain;

import com.fitness.procoach.coach.domain.CoachId;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DietTest {

    private static final CoachId COACH = CoachId.of(UUID.randomUUID());
    private static final AthleteId ATHLETE = AthleteId.of(UUID.randomUUID());
    private static final UUID AUTHOR = UUID.randomUUID();
    private static final Macronutrients MACROS = Macronutrients.of(2500, 180, 250, 80);

    @Test
    void create_shouldBuildFirstVersionAsDraft() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);

        assertThat(diet.version()).isEqualTo(1);
        assertThat(diet.status()).isEqualTo(DietStatus.DRAFT);
        assertThat(diet.objective()).isEqualTo(DietObjective.HYPERTROPHY);
        assertThat(diet.macros()).isEqualTo(MACROS);
        assertThat(diet.coachId()).isEqualTo(COACH);
        assertThat(diet.athleteId()).isEqualTo(ATHLETE);
        assertThat(diet.previousVersionId()).isNull();
        assertThat(diet.isReadOnly()).isFalse();
        assertThat(diet.isDeleted()).isFalse();
        assertThat(diet.createdBy()).isEqualTo(AUTHOR);
    }

    @Test
    void create_shouldEmitDietCreatedEvent() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        assertThat(diet.domainEvents()).hasSize(1);
        assertThat(diet.domainEvents().get(0)).isInstanceOf(DietCreated.class);
    }

    @Test
    void createNewVersion_shouldChainHistoryAndFreezePreviousVersion() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        Macronutrients newMacros = Macronutrients.of(2200, 200, 200, 60);
        Diet v2 = v1.createNewVersion(DietObjective.CUTTING, newMacros, "Redução de calorias", AUTHOR);

        assertThat(v2.version()).isEqualTo(2);
        assertThat(v2.previousVersionId()).isEqualTo(v1.id());
        assertThat(v2.macros()).isEqualTo(newMacros);
        assertThat(v2.status()).isEqualTo(DietStatus.DRAFT);
        assertThat(v2.changeReason()).isEqualTo("Redução de calorias");
        assertThat(v1.isReadOnly()).isTrue();
        assertThat(v1.domainEvents()).hasSize(1);
        assertThat(v1.domainEvents().get(0)).isInstanceOf(DietCreated.class);
        assertThat(v2.domainEvents()).hasSize(1);
        assertThat(v2.domainEvents().get(0)).isInstanceOf(DietVersioned.class);
    }

    @Test
    void createNewVersion_shouldRequireChangeReason() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        assertThatThrownBy(() -> v1.createNewVersion(DietObjective.CUTTING, MACROS, "  ", AUTHOR))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("changeReason");
    }

    @Test
    void createNewVersion_shouldRejectFromReadOnlyVersion() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        v1.createNewVersion(DietObjective.CUTTING, MACROS, "Ajuste", AUTHOR);

        assertThatThrownBy(() -> v1.createNewVersion(DietObjective.CUTTING, MACROS, "Outro", AUTHOR))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-only");
    }

    @Test
    void createNewVersion_shouldRejectFromDeletedDiet() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        v1.softDelete(AUTHOR);

        assertThatThrownBy(() -> v1.createNewVersion(DietObjective.CUTTING, MACROS, "Ajuste", AUTHOR))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("deleted");
    }

    @Test
    void changeStatus_shouldFollowApprovalFlow() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        diet.changeStatus(DietStatus.IN_REVIEW);
        assertThat(diet.status()).isEqualTo(DietStatus.IN_REVIEW);

        diet.changeStatus(DietStatus.APPROVED);
        assertThat(diet.status()).isEqualTo(DietStatus.APPROVED);

        diet.changeStatus(DietStatus.ARCHIVED);
        assertThat(diet.status()).isEqualTo(DietStatus.ARCHIVED);
    }

    @Test
    void changeStatus_shouldEmitDietStatusChangedEvent() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        diet.changeStatus(DietStatus.IN_REVIEW);

        assertThat(diet.domainEvents()).hasSize(2);
        assertThat(diet.domainEvents().get(1)).isInstanceOf(DietStatusChanged.class);
    }

    @Test
    void changeStatus_shouldBlockInvalidTransitions() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        assertThatThrownBy(() -> diet.changeStatus(DietStatus.APPROVED))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid status transition");
    }

    @Test
    void changeStatus_shouldRejectOnReadOnlyVersion() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        v1.createNewVersion(DietObjective.CUTTING, MACROS, "Ajuste", AUTHOR);

        assertThatThrownBy(() -> v1.changeStatus(DietStatus.IN_REVIEW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-only");
    }

    @Test
    void softDelete_shouldMarkAsDeletedAndEmitEvent() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        diet.softDelete(AUTHOR);

        assertThat(diet.isDeleted()).isTrue();
        assertThat(diet.domainEvents()).hasSize(2);
        assertThat(diet.domainEvents().get(1)).isInstanceOf(DietDeleted.class);
    }

    @Test
    void softDelete_shouldBeIdempotent() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        diet.softDelete(AUTHOR);
        diet.softDelete(AUTHOR);

        assertThat(diet.isDeleted()).isTrue();
        assertThat(diet.domainEvents()).hasSize(2);
    }

    @Test
    void macronutrients_shouldRejectInvalidValues() {
        // calories must be > 0
        assertThatThrownBy(() -> Macronutrients.of(0, 180, 250, 80))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("calories");
        assertThatThrownBy(() -> Macronutrients.of(-100, 180, 250, 80))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("calories");
        // protein must be >= 0 (zero allowed but generates CRITICAL warning)
        assertThatThrownBy(() -> Macronutrients.of(2500, -1, 250, 80))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("protein");
        // carbohydrates must be >= 0 (zero allowed for ketogenic/peak week)
        assertThatThrownBy(() -> Macronutrients.of(2500, 180, -1, 80))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("carbohydrates");
        // fat must be >= 0 (zero allowed for specific strategies)
        assertThatThrownBy(() -> Macronutrients.of(2500, 180, 250, -5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fat");
        // at least one macro must be positive
        assertThatThrownBy(() -> Macronutrients.of(100, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least one macronutrient");
    }

    @Test
    void macronutrients_shouldAllowZeroProtein() {
        // Zero protein (edge case, generates CRITICAL warning)
        Macronutrients zeroProtein = Macronutrients.of(2000, 0, 200, 100);
        assertThat(zeroProtein.protein()).isZero();
    }

    @Test
    void macronutrients_shouldAllowZeroCarbohydratesAndFat() {
        // Zero carbs (ketogenic)
        Macronutrients keto = Macronutrients.of(2000, 150, 0, 150);
        assertThat(keto.carbohydrates()).isZero();
        // Zero fat (specific strategy)
        Macronutrients lowFat = Macronutrients.of(2000, 150, 200, 0);
        assertThat(lowFat.fat()).isZero();
    }

    @Test
    void clearDomainEvents_shouldEmptyTheList() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        diet.clearDomainEvents();

        assertThat(diet.domainEvents()).isEmpty();
    }

    // ===== T-085: Meal Tests =====

    private static final Macronutrients EGG_MACROS = Macronutrients.of(143, 13.0, 1.6, 9.5);
    private static final Macronutrients RICE_MACROS = Macronutrients.of(130, 2.7, 28.0, 0.3);
    private static final Macronutrients CHICKEN_MACROS = Macronutrients.of(165, 31.0, 0.1, 3.6);

    @Test
    void meals_shouldInitiallyBeEmpty() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);

        assertThat(diet.meals()).isEmpty();
    }

    @Test
    void addMeal_shouldAddMealToDiet() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", "Pós-jejum", null);

        diet.addMeal(meal);

        assertThat(diet.meals()).hasSize(1);
        assertThat(diet.meals().get(0)).isEqualTo(meal);
    }

    @Test
    void addMeal_shouldRecalculateMacrosFromMeals() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        MealItem item = MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS);
        meal.addItem(item);

        diet.addMeal(meal);

        // Macros should be recalculated from meal items
        Macronutrients totals = diet.calculateTotalsFromMeals();
        assertThat(totals.calories()).isEqualTo(143);
        assertThat(totals.protein()).isEqualTo(13.0);
        assertThat(totals.carbohydrates()).isEqualTo(1.6);
        assertThat(totals.fat()).isEqualTo(9.5);
    }

    @Test
    void addMeal_shouldRejectOnReadOnlyVersion() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        v1.createNewVersion(DietObjective.CUTTING, MACROS, "Ajuste", AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);

        assertThatThrownBy(() -> v1.addMeal(meal))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-only");
    }

    @Test
    void addMeal_shouldRejectOnDeletedDiet() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        diet.softDelete(AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);

        assertThatThrownBy(() -> diet.addMeal(meal))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("deleted");
    }

    @Test
    void removeMeal_shouldRemoveMealAndRecalculate() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal1 = Meal.create("Café da manhã", 1, "07:00", null, null);
        MealItem item1 = MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS);
        meal1.addItem(item1);
        Meal meal2 = Meal.create("Almoço", 2, "12:00", null, null);
        MealItem item2 = MealItem.create("food2", "Frango", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "1 filé", "grelhado", CHICKEN_MACROS);
        meal2.addItem(item2);
        diet.addMeal(meal1);
        diet.addMeal(meal2);

        boolean removed = diet.removeMeal(meal1.id());

        assertThat(removed).isTrue();
        assertThat(diet.meals()).hasSize(1);
        assertThat(diet.meals().get(0).id()).isEqualTo(meal2.id());

        // Macros should be recalculated
        Macronutrients totals = diet.calculateTotalsFromMeals();
        assertThat(totals.calories()).isEqualTo(165);
        assertThat(totals.protein()).isEqualTo(31.0);
    }

    @Test
    void removeMeal_shouldReturnFalseForNonExistentMeal() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        diet.addMeal(meal);

        boolean removed = diet.removeMeal(MealId.random());

        assertThat(removed).isFalse();
        assertThat(diet.meals()).hasSize(1);
    }

    @Test
    void removeMeal_shouldRejectOnReadOnlyVersion() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        v1.addMeal(meal);
        v1.createNewVersion(DietObjective.CUTTING, MACROS, "Ajuste", AUTHOR);

        assertThatThrownBy(() -> v1.removeMeal(meal.id()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-only");
    }

    @Test
    void createNewVersion_shouldCopyMealsAndItems() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", "Pós-jejum", null);
        MealItem item = MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS);
        meal.addItem(item);
        v1.addMeal(meal);

        Macronutrients newMacros = Macronutrients.of(2600, 200, 250, 85);
        Diet v2 = v1.createNewVersion(DietObjective.HYPERTROPHY, newMacros, "Ajuste de macros", AUTHOR);

        // v1 should be read-only
        assertThat(v1.isReadOnly()).isTrue();

        // v2 should have copied meals with new IDs
        assertThat(v2.meals()).hasSize(1);
        Meal copiedMeal = v2.meals().get(0);
        assertThat(copiedMeal.name()).isEqualTo("Café da manhã");
        assertThat(copiedMeal.order()).isEqualTo(1);
        assertThat(copiedMeal.time()).isEqualTo("07:00");
        assertThat(copiedMeal.notes()).isEqualTo("Pós-jejum");
        assertThat(copiedMeal.id()).isNotEqualTo(meal.id()); // new ID

        // Items should be copied with new IDs and snapshot macros
        assertThat(copiedMeal.items()).hasSize(1);
        MealItem copiedItem = copiedMeal.items().get(0);
        assertThat(copiedItem.name()).isEqualTo("Ovo");
        assertThat(copiedItem.macrosSnapshot()).isEqualTo(EGG_MACROS);
        assertThat(copiedItem.id()).isNotEqualTo(item.id()); // new ID

        // v2 macros should be recalculated from copied items
        Macronutrients v2Totals = v2.calculateTotalsFromMeals();
        assertThat(v2Totals.calories()).isEqualTo(143);
        assertThat(v2Totals.protein()).isEqualTo(13.0);

        // v2 should emit DietVersioned event
        assertThat(v2.domainEvents()).hasSize(1);
        assertThat(v2.domainEvents().get(0)).isInstanceOf(DietVersioned.class);
    }

    @Test
    void recalculateMacrosFromMeals_shouldUpdateMacrosWhenItemsChange() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        MealItem item = MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS);
        meal.addItem(item);
        diet.addMeal(meal);

        // Add another item
        MealItem item2 = MealItem.create("food2", "Arroz", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "1 xícara", "cozido", RICE_MACROS);
        meal.addItem(item2);
        diet.recalculateMacrosFromMeals();

        Macronutrients totals = diet.calculateTotalsFromMeals();
        assertThat(totals.calories()).isEqualTo(143 + 130);
        assertThat(totals.protein()).isEqualTo(13.0 + 2.7);
        assertThat(totals.carbohydrates()).isEqualTo(1.6 + 28.0);
        assertThat(totals.fat()).isEqualTo(9.5 + 0.3);
    }

    @Test
    void calculateTotalsFromMeals_shouldReturnStoredMacrosWhenNoMeals() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);

        Macronutrients totals = diet.calculateTotalsFromMeals();

        assertThat(totals).isEqualTo(MACROS);
    }

    @Test
    void meals_shouldReturnUnmodifiableList() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        diet.addMeal(meal);

        assertThatThrownBy(() -> diet.meals().add(meal))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void addAndRemoveMealItem_shouldEncapsulateAndRecalculateMacros() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        diet.addMeal(meal);

        MealItem egg = MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS);
        diet.addMealItem(meal.id(), egg);

        assertThat(diet.meals().get(0).items()).hasSize(1);
        assertThat(diet.macros().calories()).isEqualTo(143);

        boolean removed = diet.removeMealItem(meal.id(), egg.id());
        assertThat(removed).isTrue();
        assertThat(diet.meals().get(0).items()).isEmpty();
    }

    @Test
    void mealAndSupplementMutations_shouldRejectOutsideDraft() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        MealItem egg = MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS);
        meal.addItem(egg);
        diet.addMeal(meal);
        Supplement supp = Supplement.create("Creatina", "5g", "Pós-treino", false);
        diet.addSupplement(supp);

        diet.changeStatus(DietStatus.IN_REVIEW);
        assertThatThrownBy(() -> diet.addMeal(Meal.create("Almoço", 2, "12:00", null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IN_REVIEW");
        assertThatThrownBy(() -> diet.removeMeal(meal.id()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IN_REVIEW");
        assertThatThrownBy(() -> diet.addMealItem(meal.id(), egg))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IN_REVIEW");
        assertThatThrownBy(() -> diet.removeMealItem(meal.id(), egg.id()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IN_REVIEW");
        assertThatThrownBy(() -> diet.addSupplement(supp))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IN_REVIEW");
        assertThatThrownBy(() -> diet.removeSupplement("Creatina"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IN_REVIEW");

        diet.changeStatus(DietStatus.APPROVED);
        assertThatThrownBy(() -> diet.addMealItem(meal.id(), egg))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APPROVED");
    }

    @Test
    void archiveSuperseded_shouldArchiveReadOnlyApprovedVersion() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        v1.changeStatus(DietStatus.IN_REVIEW);
        v1.changeStatus(DietStatus.APPROVED);
        v1.createNewVersion(DietObjective.CUTTING, MACROS, "Ajuste", AUTHOR);

        assertThat(v1.isReadOnly()).isTrue();
        v1.archiveSuperseded();

        assertThat(v1.status()).isEqualTo(DietStatus.ARCHIVED);
    }

    // ===== T-112 (#254): targetMacros separation & updateMealItem =====

    @Test
    void mealMutations_shouldNeverOverwriteTargetMacrosAndFallbackWhenEmpty() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        diet.addMeal(meal);

        // Empty meal still falls back to targetMacros
        assertThat(diet.targetMacros()).isEqualTo(MACROS);
        assertThat(diet.calculateTotalsFromMeals()).isEqualTo(MACROS);

        MealItem egg = MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS);
        diet.addMealItem(meal.id(), egg);

        // targetMacros untouched, totals reflect item
        assertThat(diet.targetMacros()).isEqualTo(MACROS);
        assertThat(diet.calculateTotalsFromMeals()).isEqualTo(EGG_MACROS);

        // Removing the last item falls back to targetMacros instead of staying stuck at 143 kcal
        diet.removeMealItem(meal.id(), egg.id());
        assertThat(diet.targetMacros()).isEqualTo(MACROS);
        assertThat(diet.calculateTotalsFromMeals()).isEqualTo(MACROS);
    }

    @Test
    void createNewVersion_shouldPreserveNewTargetMacrosWhileCopyingMealItems() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.HYPERTROPHY, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        meal.addItem(MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS));
        v1.addMeal(meal);

        Macronutrients v2Targets = Macronutrients.of(2800, 200, 300, 85);
        Diet v2 = v1.createNewVersion(DietObjective.BULKING, v2Targets, "Subir metas para bulking", AUTHOR);

        assertThat(v2.targetMacros()).isEqualTo(v2Targets);
        assertThat(v2.calculateTotalsFromMeals()).isEqualTo(EGG_MACROS);
        assertThat(v1.targetMacros()).isEqualTo(MACROS);
        assertThat(v1.isReadOnly()).isTrue();
    }

    @Test
    void updateMealItem_shouldUpdateSnapshotRecalculateTotalsAndRejectNonEditableStates() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        Meal meal = Meal.create("Café da manhã", 1, "07:00", null, null);
        MealItem egg = MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS);
        meal.addItem(egg);
        diet.addMeal(meal);

        Macronutrients updatedMacros = Macronutrients.of(214.5, 19.5, 2.4, 14.25);
        MealItem updated = diet.updateMealItem(meal.id(), egg.id(), 150.0, "3 un", "mexido", updatedMacros);

        assertThat(updated.id()).isEqualTo(egg.id());
        assertThat(updated.quantityG()).isEqualTo(150.0);
        assertThat(updated.householdMeasure()).isEqualTo("3 un");
        assertThat(updated.preparation()).isEqualTo("mexido");
        assertThat(diet.targetMacros()).isEqualTo(MACROS);
        assertThat(diet.calculateTotalsFromMeals()).isEqualTo(updatedMacros);

        assertThatThrownBy(() -> diet.updateMealItem(MealId.random(), egg.id(), 150, null, null, updatedMacros))
                .isInstanceOf(MealNotFoundException.class);
        assertThatThrownBy(() -> diet.updateMealItem(meal.id(), MealItemId.random(), 150, null, null, updatedMacros))
                .isInstanceOf(MealItemNotFoundException.class);

        // Freeze by creating v2 -> v1 is read-only
        Diet v2 = diet.createNewVersion(DietObjective.CUTTING, MACROS, "Nova versão", AUTHOR);
        assertThatThrownBy(() -> diet.updateMealItem(meal.id(), egg.id(), 200, null, null, updatedMacros))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-only");

        // Transition v2 out of DRAFT -> blocked
        MealId v2MealId = v2.meals().get(0).id();
        MealItemId v2ItemId = v2.meals().get(0).items().get(0).id();
        v2.changeStatus(DietStatus.IN_REVIEW);
        assertThatThrownBy(() -> v2.updateMealItem(v2MealId, v2ItemId, 200, null, null, updatedMacros))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IN_REVIEW");
    }

    // ===== T-035 (#74): Cadeia v1->v2->v3, transições de status e auditoria de domínio =====

    @Test
    void createNewVersion_shouldChainV1ToV2ToV3PreservingPreviousVersionsImmutable() {
        UUID author1 = UUID.randomUUID();
        UUID author2 = UUID.randomUUID();
        UUID author3 = UUID.randomUUID();

        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, author1);
        Meal v1Meal = Meal.create("Café da manhã", 1, "07:00", "Pré-treino", null);
        v1Meal.addItem(MealItem.create("food1", "Ovo", FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, 100, "2 un", "cozido", EGG_MACROS));
        v1.addMeal(v1Meal);
        v1.addSupplement(Supplement.create("Creatina", "5g", "Pós-treino", false));

        Macronutrients v2Macros = Macronutrients.of(2200, 190, 210, 65);
        Diet v2 = v1.createNewVersion(DietObjective.MAINTENANCE, v2Macros, "Reavaliação mês 2", author2);
        v2.addMeal(Meal.create("Almoço", 2, "12:30", null, null));

        Macronutrients v3Macros = Macronutrients.of(2800, 200, 320, 80);
        Diet v3 = v2.createNewVersion(DietObjective.BULKING, v3Macros, "Início de superávit", author3);
        v3.addSupplement(Supplement.create("Ômega 3", "2g", "Jantar", false));

        // Cadeia encadeada v1 -> v2 -> v3
        assertThat(v1.version()).isEqualTo(1);
        assertThat(v1.previousVersionId()).isNull();
        assertThat(v1.isReadOnly()).isTrue();

        assertThat(v2.version()).isEqualTo(2);
        assertThat(v2.previousVersionId()).isEqualTo(v1.id());
        assertThat(v2.isReadOnly()).isTrue();
        assertThat(v2.changeReason()).isEqualTo("Reavaliação mês 2");
        assertThat(v2.createdBy()).isEqualTo(author2);

        assertThat(v3.version()).isEqualTo(3);
        assertThat(v3.previousVersionId()).isEqualTo(v2.id());
        assertThat(v3.isReadOnly()).isFalse();
        assertThat(v3.status()).isEqualTo(DietStatus.DRAFT);
        assertThat(v3.changeReason()).isEqualTo("Início de superávit");
        assertThat(v3.createdBy()).isEqualTo(author3);

        // Versões anteriores permanecem intactas (sem sobrescrita)
        assertThat(v1.objective()).isEqualTo(DietObjective.CUTTING);
        assertThat(v1.targetMacros()).isEqualTo(MACROS);
        assertThat(v1.meals()).hasSize(1);
        assertThat(v1.supplements()).hasSize(1);
        assertThat(v1.createdBy()).isEqualTo(author1);

        assertThat(v2.objective()).isEqualTo(DietObjective.MAINTENANCE);
        assertThat(v2.targetMacros()).isEqualTo(v2Macros);
        assertThat(v2.meals()).hasSize(2);
        assertThat(v2.supplements()).hasSize(1);

        assertThat(v3.objective()).isEqualTo(DietObjective.BULKING);
        assertThat(v3.targetMacros()).isEqualTo(v3Macros);
        assertThat(v3.meals()).hasSize(2);
        assertThat(v3.supplements()).hasSize(2);

        // Eventos DietVersioned carregam metadados de quem/quando/motivo
        DietVersioned v2Event = (DietVersioned) v2.domainEvents().get(0);
        assertThat(v2Event.dietId()).isEqualTo(v2.id());
        assertThat(v2Event.previousVersionId()).isEqualTo(v1.id());
        assertThat(v2Event.version()).isEqualTo(2);
        assertThat(v2Event.changeReason()).isEqualTo("Reavaliação mês 2");
        assertThat(v2Event.changedBy()).isEqualTo(author2);
        assertThat(v2Event.occurredAt()).isNotNull();

        DietVersioned v3Event = (DietVersioned) v3.domainEvents().get(0);
        assertThat(v3Event.dietId()).isEqualTo(v3.id());
        assertThat(v3Event.previousVersionId()).isEqualTo(v2.id());
        assertThat(v3Event.version()).isEqualTo(3);
        assertThat(v3Event.changeReason()).isEqualTo("Início de superávit");
        assertThat(v3Event.changedBy()).isEqualTo(author3);
        assertThat(v3Event.occurredAt()).isNotNull();

        // Versões congeladas (v1 e v2) bloqueiam novas versões e alterações de status
        assertThatThrownBy(() -> v1.createNewVersion(DietObjective.CUTTING, MACROS, "Tentativa", author3))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-only");
        assertThatThrownBy(() -> v2.createNewVersion(DietObjective.CUTTING, MACROS, "Tentativa", author3))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-only");
        assertThatThrownBy(() -> v2.changeStatus(DietStatus.IN_REVIEW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-only");
    }

    @Test
    void createNewVersion_shouldRejectNullChangeReason() {
        Diet v1 = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        assertThatThrownBy(() -> v1.createNewVersion(DietObjective.CUTTING, MACROS, null, AUTHOR))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("changeReason");
    }

    @Test
    void changeStatus_shouldBlockAllInvalidTransitionsAcrossLifecycle() {
        // A partir de DRAFT: apenas IN_REVIEW é válida
        Diet draft = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        for (DietStatus invalid : new DietStatus[]{DietStatus.DRAFT, DietStatus.APPROVED, DietStatus.ARCHIVED}) {
            assertThatThrownBy(() -> draft.changeStatus(invalid))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Invalid status transition");
        }

        // A partir de IN_REVIEW: apenas APPROVED é válida
        draft.changeStatus(DietStatus.IN_REVIEW);
        for (DietStatus invalid : new DietStatus[]{DietStatus.DRAFT, DietStatus.IN_REVIEW, DietStatus.ARCHIVED}) {
            assertThatThrownBy(() -> draft.changeStatus(invalid))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Invalid status transition");
        }

        // A partir de APPROVED: apenas ARCHIVED é válida
        draft.changeStatus(DietStatus.APPROVED);
        for (DietStatus invalid : new DietStatus[]{DietStatus.DRAFT, DietStatus.IN_REVIEW, DietStatus.APPROVED}) {
            assertThatThrownBy(() -> draft.changeStatus(invalid))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Invalid status transition");
        }

        // A partir de ARCHIVED (estado terminal): nenhuma transição é válida
        draft.changeStatus(DietStatus.ARCHIVED);
        for (DietStatus invalid : DietStatus.values()) {
            assertThatThrownBy(() -> draft.changeStatus(invalid))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Invalid status transition");
        }
    }

    @Test
    void changeStatus_shouldRejectNullStatusAndDeletedDiet() {
        Diet diet = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);

        assertThatThrownBy(() -> diet.changeStatus(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("newStatus");

        diet.softDelete(AUTHOR);
        assertThatThrownBy(() -> diet.changeStatus(DietStatus.IN_REVIEW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("deleted");
    }

    @Test
    void archiveSuperseded_shouldIgnoreNonApprovedOrDeletedDiets() {
        Diet draft = Diet.create(COACH, ATHLETE, DietObjective.CUTTING, MACROS, AUTHOR);
        draft.archiveSuperseded();
        assertThat(draft.status()).isEqualTo(DietStatus.DRAFT);

        draft.changeStatus(DietStatus.IN_REVIEW);
        draft.archiveSuperseded();
        assertThat(draft.status()).isEqualTo(DietStatus.IN_REVIEW);

        draft.changeStatus(DietStatus.APPROVED);
        draft.softDelete(AUTHOR);
        draft.archiveSuperseded();
        assertThat(draft.status()).isEqualTo(DietStatus.APPROVED);
    }
}
