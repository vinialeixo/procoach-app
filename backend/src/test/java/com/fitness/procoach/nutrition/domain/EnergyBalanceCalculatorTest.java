package com.fitness.procoach.nutrition.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.procoach.nutrition.domain.EnergyBalance.Classification;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class EnergyBalanceCalculatorTest {

	private static final BigDecimal GET = new BigDecimal("1602");

	@Test
	void dietaAbaixoDoGetEhDeficit() {
		EnergyBalance balance = EnergyBalanceCalculator.calculate(1400, GET);

		assertThat(balance.balanceKcal()).isEqualByComparingTo("-202");
		assertThat(balance.balancePercent()).isEqualByComparingTo("-12.61");
		assertThat(balance.classification()).isEqualTo(Classification.DEFICIT);
		assertThat(balance.getKcal()).isEqualByComparingTo("1602");
	}

	@Test
	void dietaAcimaDoGetEhSuperavit() {
		EnergyBalance balance = EnergyBalanceCalculator.calculate(2000, GET);

		assertThat(balance.balanceKcal()).isEqualByComparingTo("398");
		assertThat(balance.balancePercent()).isEqualByComparingTo("24.84");
		assertThat(balance.classification()).isEqualTo(Classification.SURPLUS);
	}

	@Test
	void dietaProximaDoGetEhManutencao() {
		// 1650 = +48 kcal = +3,00% do GET, dentro de ±5%.
		EnergyBalance balance = EnergyBalanceCalculator.calculate(1650, GET);

		assertThat(balance.balanceKcal()).isEqualByComparingTo("48");
		assertThat(balance.balancePercent()).isEqualByComparingTo("3.00");
		assertThat(balance.classification()).isEqualTo(Classification.MAINTENANCE);
	}

	@Test
	void limiteDeCincoPorCentoAindaEhManutencao() {
		// GET 2000: 1900 = −100 kcal = exatamente −5,00%.
		EnergyBalance balance = EnergyBalanceCalculator.calculate(1900, new BigDecimal("2000"));

		assertThat(balance.balancePercent()).isEqualByComparingTo("-5.00");
		assertThat(balance.classification()).isEqualTo(Classification.MAINTENANCE);
	}

	@Test
	void logoAlemDoLimiteDeixaDeSerManutencao() {
		EnergyBalance balance = EnergyBalanceCalculator.calculate(1899, new BigDecimal("2000"));

		assertThat(balance.classification()).isEqualTo(Classification.DEFICIT);
	}

	@Test
	void getInvalidoEhRecusado() {
		assertThatThrownBy(() -> EnergyBalanceCalculator.calculate(1500, BigDecimal.ZERO))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> EnergyBalanceCalculator.calculate(1500, null))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void calculateComDietUsaTotaisDasRefeicoesComFallbackParaTargetMacros() {
		Diet diet = Diet.create(
				com.fitness.procoach.coach.domain.CoachId.of(java.util.UUID.randomUUID()),
				AthleteId.of(java.util.UUID.randomUUID()),
				DietObjective.CUTTING,
				Macronutrients.of(2000, 160, 200, 60),
				java.util.UUID.randomUUID());

		// Modo MACRO_BUDGET (sem itens): usa targetMacros (2000 vs 1602 = SURPLUS +398)
		EnergyBalance fallbackBalance = EnergyBalanceCalculator.calculate(diet, GET);
		assertThat(fallbackBalance.balanceKcal()).isEqualByComparingTo("398");
		assertThat(fallbackBalance.classification()).isEqualTo(Classification.SURPLUS);

		// Modo MEAL_PLAN (com itens somando 1400 kcal): usa calculateTotalsFromMeals (1400 vs 1602 = DEFICIT -202)
		Meal meal = Meal.create("Almoço", 1, "12:00", null, null);
		meal.addItem(MealItem.create("taco:1", "Refeição completa", FoodSource.TACO, FoodKind.FOOD,
				FoodState.RAW, 400, null, null, Macronutrients.of(1400, 120, 140, 40)));
		diet.addMeal(meal);

		assertThat(diet.targetMacros().calories()).isEqualTo(2000);
		EnergyBalance mealBalance = EnergyBalanceCalculator.calculate(diet, GET);
		assertThat(mealBalance.balanceKcal()).isEqualByComparingTo("-202");
		assertThat(mealBalance.classification()).isEqualTo(Classification.DEFICIT);
	}
}
