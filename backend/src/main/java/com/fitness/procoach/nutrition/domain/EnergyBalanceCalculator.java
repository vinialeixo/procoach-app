package com.fitness.procoach.nutrition.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Cálculo do déficit/superávit calórico de uma dieta (T-030/US-07). Função pura:
 * o GET vem do módulo de avaliação (T-025); aqui só se compara com as calorias.
 *
 * <p>Dentro de ±{@link #MAINTENANCE_THRESHOLD_PERCENT}% do GET a dieta é de
 * manutenção; fora disso, déficit (abaixo) ou superávit (acima).</p>
 */
public final class EnergyBalanceCalculator {

	/** Faixa (em % do GET) considerada manutenção. */
	public static final BigDecimal MAINTENANCE_THRESHOLD_PERCENT = new BigDecimal("5");

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	private EnergyBalanceCalculator() {
	}

	/**
	 * Calcula o balanço energético a partir dos totais calculados das refeições da dieta,
	 * com fallback automático para {@code targetMacros} quando não há itens (T-112 / #254).
	 */
	public static EnergyBalance calculate(Diet diet, BigDecimal getKcal) {
		Objects.requireNonNull(diet, "diet");
		return calculate(diet.calculateTotalsFromMeals().calories(), getKcal);
	}

	/**
	 * Calcula o balanço energético integrado (T-117 / #259, Modelo Completo #251):
	 * {@code GET = baseGetKcal (TMB × NEAT) + tefKcal + trainingKcal}.
	 */
	public static EnergyBalance calculate(Diet diet, BigDecimal tmbKcal, BigDecimal baseGetKcal,
			BigDecimal tefKcal, BigDecimal trainingKcal) {
		Objects.requireNonNull(diet, "diet");
		return calculate(diet.calculateTotalsFromMeals().calories(), tmbKcal, baseGetKcal, tefKcal, trainingKcal);
	}

	public static EnergyBalance calculate(double dietCalories, BigDecimal tmbKcal, BigDecimal baseGetKcal,
			BigDecimal tefKcal, BigDecimal trainingKcal) {
		if (baseGetKcal == null || baseGetKcal.signum() <= 0) {
			throw new IllegalArgumentException("baseGetKcal must be greater than zero");
		}
		BigDecimal tmb = tmbKcal != null ? tmbKcal.setScale(0, RoundingMode.HALF_UP) : BigDecimal.ZERO;
		BigDecimal neat = baseGetKcal.subtract(tmb).max(BigDecimal.ZERO).setScale(0, RoundingMode.HALF_UP);
		BigDecimal tef = tefKcal != null ? tefKcal.max(BigDecimal.ZERO).setScale(0, RoundingMode.HALF_UP) : BigDecimal.ZERO;
		BigDecimal training = trainingKcal != null ? trainingKcal.max(BigDecimal.ZERO).setScale(0, RoundingMode.HALF_UP)
				: BigDecimal.ZERO;
		BigDecimal totalGet = baseGetKcal.add(tef).add(training).setScale(0, RoundingMode.HALF_UP);

		EnergyBalance base = calculate(dietCalories, totalGet);
		return new EnergyBalance(base.getKcal(), base.balanceKcal(), base.balancePercent(), base.classification(),
				tmb, neat, tef, training);
	}

	public static EnergyBalance calculate(double dietCalories, BigDecimal getKcal) {
		if (getKcal == null || getKcal.signum() <= 0) {
			throw new IllegalArgumentException("getKcal must be greater than zero");
		}
		BigDecimal balance = BigDecimal.valueOf(dietCalories).subtract(getKcal).setScale(0, RoundingMode.HALF_UP);
		BigDecimal percent = balance.divide(getKcal, 6, RoundingMode.HALF_UP)
				.multiply(HUNDRED)
				.setScale(2, RoundingMode.HALF_UP);
		EnergyBalance.Classification classification;
		if (percent.abs().compareTo(MAINTENANCE_THRESHOLD_PERCENT) <= 0) {
			classification = EnergyBalance.Classification.MAINTENANCE;
		}
		else if (percent.signum() < 0) {
			classification = EnergyBalance.Classification.DEFICIT;
		}
		else {
			classification = EnergyBalance.Classification.SURPLUS;
		}
		return new EnergyBalance(getKcal, balance, percent, classification);
	}
}
