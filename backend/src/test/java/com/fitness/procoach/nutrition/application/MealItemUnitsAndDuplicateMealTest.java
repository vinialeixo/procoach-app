package com.fitness.procoach.nutrition.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.procoach.assessment.application.AssessmentApplicationService;
import com.fitness.procoach.athlete.application.AthleteAccessService;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.coach.application.CoachApplicationService;
import com.fitness.procoach.coach.domain.CoachId;
import com.fitness.procoach.notification.application.NotificationService;
import com.fitness.procoach.nutrition.domain.AthleteId;
import com.fitness.procoach.nutrition.domain.Diet;
import com.fitness.procoach.nutrition.domain.DietId;
import com.fitness.procoach.nutrition.domain.DietObjective;
import com.fitness.procoach.nutrition.domain.DietRepository;
import com.fitness.procoach.nutrition.domain.DietStatus;
import com.fitness.procoach.nutrition.domain.Food;
import com.fitness.procoach.nutrition.domain.FoodId;
import com.fitness.procoach.nutrition.domain.FoodKind;
import com.fitness.procoach.nutrition.domain.FoodMacros;
import com.fitness.procoach.nutrition.domain.FoodRepository;
import com.fitness.procoach.nutrition.domain.FoodSource;
import com.fitness.procoach.nutrition.domain.FoodState;
import com.fitness.procoach.nutrition.domain.Macronutrients;
import com.fitness.procoach.nutrition.domain.Meal;
import com.fitness.procoach.nutrition.domain.MealItem;
import com.fitness.procoach.nutrition.domain.QuantityUnit;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Testes unitários de T-122 (#264):
 * - Conversão de quantityUnit/quantityValue via Food.householdMeasureGrams e cálculo automático de macros
 * - Snapshot de foodGroup (Food.category) no MealItem
 * - Peso cozido estimado (estimatedCookedWeightG) mantendo FoodState.RAW (decisão #252 Opção 2)
 * - Duplicação de refeição em rascunho com recálculo de totais e AuditLog
 */
class MealItemUnitsAndDuplicateMealTest {

    private DietRepository dietRepository;
    private FoodRepository foodRepository;
    private CoachApplicationService coachService;
    private AthleteAccessService athleteAccessService;
    private AssessmentApplicationService assessmentService;
    private AuditService auditService;
    private NotificationService notificationService;
    private DietApplicationService service;

    private UUID userId;
    private CoachId coachId;
    private UUID athleteId;
    private Diet diet;
    private Meal meal;

    @BeforeEach
    void setUp() {
        dietRepository = mock(DietRepository.class);
        foodRepository = mock(FoodRepository.class);
        coachService = mock(CoachApplicationService.class);
        athleteAccessService = mock(AthleteAccessService.class);
        assessmentService = mock(AssessmentApplicationService.class);
        auditService = mock(AuditService.class);
        notificationService = mock(NotificationService.class);

        service = new DietApplicationService(dietRepository, foodRepository, coachService,
                athleteAccessService, assessmentService, null, auditService, notificationService);

        userId = UUID.randomUUID();
        coachId = CoachId.of(UUID.randomUUID());
        athleteId = UUID.randomUUID();

        diet = Diet.create(coachId, AthleteId.of(athleteId), DietObjective.MAINTENANCE,
                Macronutrients.of(2000, 150, 200, 65), userId);
        meal = Meal.create("Refeição 3", 3, "12:30", "Almoço", null);
        diet.addMeal(meal);

        when(coachService.requireCoachIdByUserId(userId)).thenReturn(coachId);
        when(dietRepository.findById(diet.id())).thenReturn(Optional.of(diet));
        when(dietRepository.save(any(Diet.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void addMealItem_withTwoUnitsOfEgg_convertsToGramsCalculatesMacrosAndSnapshotsFoodGroup() {
        Food egg = Food.reconstitute(
                FoodId.random(), "taco:ovo", "Ovo de galinha inteiro", "Ovos e derivados",
                new FoodMacros(143.0, 13.0, 1.6, 9.5), 100.0,
                "1 unidade", 50.0, FoodSource.TACO, FoodState.RAW,
                null, true, false, Instant.now(), Instant.now());
        when(foodRepository.findById(egg.id())).thenReturn(Optional.of(egg));

        DietApplicationService.AddMealItemCommand cmd = new DietApplicationService.AddMealItemCommand(
                userId, diet.id().value(), meal.id().value(),
                egg.id().value().toString(), egg.name(), FoodSource.TACO, FoodKind.FOOD,
                FoodState.RAW, null, QuantityUnit.UNIT, 2.0,
                null, 90.0, "2 unidades", "cozido",
                null, null, null, null);

        Diet saved = service.addMealItem(userId, diet.id().value(), meal.id().value(), cmd);

        MealItem item = saved.meals().get(0).items().get(0);
        assertThat(item.quantityUnit()).isEqualTo(QuantityUnit.UNIT);
        assertThat(item.quantityValue()).isEqualTo(2.0);
        assertThat(item.quantityG()).isEqualTo(100.0);
        assertThat(item.foodGroup()).isEqualTo("Ovos e derivados");
        assertThat(item.state()).isEqualTo(FoodState.RAW);
        assertThat(item.estimatedCookedWeightG()).isEqualTo(90.0);
        assertThat(item.macrosSnapshot().calories()).isEqualTo(143.0);
        assertThat(item.macrosSnapshot().protein()).isEqualTo(13.0);
        assertThat(item.macrosSnapshot().carbohydrates()).isEqualTo(1.6);
        assertThat(item.macrosSnapshot().fat()).isEqualTo(9.5);
    }

    @Test
    void duplicateMeal_copiesItemsRecalculatesTotalsAndRecordsAuditLog() {
        MealItem chicken = MealItem.create(
                "taco:frango", "Filé de frango", FoodSource.TACO, FoodKind.FOOD, FoodState.RAW,
                150.0, QuantityUnit.GRAM, 150.0, "Carnes e derivados", 112.5,
                null, "grelhado", Macronutrients.of(180.0, 34.5, 0.0, 3.75));
        diet.addMealItem(meal.id(), chicken);

        Diet saved = service.duplicateMeal(userId, diet.id().value(), meal.id().value(),
                new DietApplicationService.DuplicateMealCommand("Refeição 5", "19:30", 5));

        assertThat(saved.meals()).hasSize(2);
        Meal duplicated = saved.meals().get(1);
        assertThat(duplicated.id()).isNotEqualTo(meal.id());
        assertThat(duplicated.name()).isEqualTo("Refeição 5");
        assertThat(duplicated.time()).isEqualTo("19:30");
        assertThat(duplicated.order()).isEqualTo(5);
        assertThat(duplicated.items()).hasSize(1);

        MealItem copiedItem = duplicated.items().get(0);
        assertThat(copiedItem.id()).isNotEqualTo(chicken.id());
        assertThat(copiedItem.foodGroup()).isEqualTo("Carnes e derivados");
        assertThat(copiedItem.estimatedCookedWeightG()).isEqualTo(112.5);
        assertThat(copiedItem.quantityUnit()).isEqualTo(QuantityUnit.GRAM);
        assertThat(copiedItem.quantityValue()).isEqualTo(150.0);

        // Totais dobrados (180 * 2 = 360 kcal), targetMacros preservado em 2000 kcal
        assertThat(saved.calculateTotalsFromMeals().calories()).isEqualTo(360.0);
        assertThat(saved.targetMacros().calories()).isEqualTo(2000.0);

        verify(auditService).record(eq("Diet"), eq(saved.id().value()), eq(athleteId),
                eq("MEAL_DUPLICATED"), eq(userId), any());
    }

    @Test
    void duplicateMeal_throwsWhenDietIsNotDraft() {
        diet.changeStatus(DietStatus.IN_REVIEW);
        diet.changeStatus(DietStatus.APPROVED);

        assertThatThrownBy(() -> service.duplicateMeal(userId, diet.id().value(), meal.id().value(),
                new DietApplicationService.DuplicateMealCommand("Refeição 5", "19:30", 5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("duplicate meal");
    }
}
