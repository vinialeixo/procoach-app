package com.fitness.procoach.training.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Modelo puro de gasto energético por atividade física via METs (T-117 / #259).
 *
 * <p>Fórmula bruta (planilha de referência): {@code MET × peso(kg) × (duraçãoMin / 60) × diasSemana}.
 * Fórmula líquida (Modelo Completo, decisão #251): {@code max(0, MET − 1) × peso(kg) × (duraçãoMin / 60) × diasSemana},
 * descontando 1 MET basal já contemplado na TMB.</p>
 */
public record ActivityEnergyExpenditure(
		Modality modality,
		BigDecimal met,
		int durationMinutes,
		int daysPerWeek) {

	private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);
	private static final BigDecimal DAYS_PER_WEEK = BigDecimal.valueOf(7);

	public enum Modality {
		STRENGTH(new BigDecimal("5.0")),
		CARDIO(new BigDecimal("4.0")),
		STRETCHING(new BigDecimal("2.5"));

		private final BigDecimal defaultMet;

		Modality(BigDecimal defaultMet) {
			this.defaultMet = defaultMet;
		}

		public BigDecimal defaultMet() {
			return defaultMet;
		}
	}

	public ActivityEnergyExpenditure {
		Objects.requireNonNull(modality, "modality must not be null");
		if (met == null || met.signum() <= 0) {
			throw new IllegalArgumentException("met must be greater than zero");
		}
		if (durationMinutes <= 0) {
			throw new IllegalArgumentException("durationMinutes must be greater than zero");
		}
		if (daysPerWeek < 1 || daysPerWeek > 7) {
			throw new IllegalArgumentException("daysPerWeek must be between 1 and 7");
		}
	}

	/**
	 * Gasto energético semanal bruto em kcal ({@code MET × peso × horas × dias}),
	 * arredondado em 2 casas decimais.
	 */
	public BigDecimal weeklyGrossKcal(BigDecimal weightKg) {
		requirePositiveWeight(weightKg);
		return weeklyKcalRaw(met, weightKg).setScale(2, RoundingMode.HALF_UP);
	}

	/**
	 * Gasto energético semanal líquido em kcal ({@code max(0, MET − 1) × peso × horas × dias}),
	 * arredondado em 2 casas decimais.
	 */
	public BigDecimal weeklyNetKcal(BigDecimal weightKg) {
		requirePositiveWeight(weightKg);
		BigDecimal netMet = met.subtract(BigDecimal.ONE).max(BigDecimal.ZERO);
		return weeklyKcalRaw(netMet, weightKg).setScale(2, RoundingMode.HALF_UP);
	}

	private BigDecimal weeklyKcalRaw(BigDecimal effectiveMet, BigDecimal weightKg) {
		BigDecimal hours = BigDecimal.valueOf(durationMinutes)
				.divide(MINUTES_PER_HOUR, 10, RoundingMode.HALF_UP);
		return effectiveMet.multiply(weightKg)
				.multiply(hours)
				.multiply(BigDecimal.valueOf(daysPerWeek));
	}

	/**
	 * Consolida o gasto energético semanal e médio diário (bruto e líquido) de uma
	 * lista de atividades prescritas para o peso informado.
	 */
	public static WeeklySummary calculateWeekly(List<ActivityEnergyExpenditure> activities, BigDecimal weightKg) {
		if (activities == null || activities.isEmpty()) {
			return WeeklySummary.ZERO;
		}
		requirePositiveWeight(weightKg);
		BigDecimal totalGross = BigDecimal.ZERO;
		BigDecimal totalNet = BigDecimal.ZERO;
		for (ActivityEnergyExpenditure activity : activities) {
			Objects.requireNonNull(activity, "activity must not be null");
			totalGross = totalGross.add(activity.weeklyKcalRaw(activity.met(), weightKg));
			BigDecimal netMet = activity.met().subtract(BigDecimal.ONE).max(BigDecimal.ZERO);
			totalNet = totalNet.add(activity.weeklyKcalRaw(netMet, weightKg));
		}
		BigDecimal weeklyGross = totalGross.setScale(2, RoundingMode.HALF_UP);
		BigDecimal dailyGross = totalGross.divide(DAYS_PER_WEEK, 0, RoundingMode.HALF_UP);
		BigDecimal weeklyNet = totalNet.setScale(2, RoundingMode.HALF_UP);
		BigDecimal dailyNet = totalNet.divide(DAYS_PER_WEEK, 0, RoundingMode.HALF_UP);
		return new WeeklySummary(weeklyGross, dailyGross, weeklyNet, dailyNet);
	}

	private static void requirePositiveWeight(BigDecimal weightKg) {
		if (weightKg == null || weightKg.signum() <= 0) {
			throw new IllegalArgumentException("weightKg must be greater than zero");
		}
	}

	/**
	 * Resumo semanal e média diária de gasto energético de treino.
	 */
	public record WeeklySummary(
			BigDecimal weeklyGrossKcal,
			BigDecimal dailyAverageGrossKcal,
			BigDecimal weeklyNetKcal,
			BigDecimal dailyAverageNetKcal) {

		public static final WeeklySummary ZERO = new WeeklySummary(
				BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
				BigDecimal.ZERO,
				BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
				BigDecimal.ZERO);
	}
}
