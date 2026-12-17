package com.fitness.procoach.training.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ActivityEnergyExpenditureTest {

	@Test
	void calculatesSpreadsheetAcceptanceCaseFor85KgStrengthAndCardio() {
		BigDecimal weightKg = new BigDecimal("85");
		ActivityEnergyExpenditure strength = new ActivityEnergyExpenditure(
				ActivityEnergyExpenditure.Modality.STRENGTH, new BigDecimal("5"), 60, 6);
		ActivityEnergyExpenditure cardio = new ActivityEnergyExpenditure(
				ActivityEnergyExpenditure.Modality.CARDIO, new BigDecimal("4"), 20, 7);

		assertThat(strength.weeklyGrossKcal(weightKg)).isEqualByComparingTo("2550.00");
		assertThat(cardio.weeklyGrossKcal(weightKg)).isEqualByComparingTo("793.33");

		ActivityEnergyExpenditure.WeeklySummary summary = ActivityEnergyExpenditure.calculateWeekly(
				List.of(strength, cardio), weightKg);

		assertThat(summary.weeklyGrossKcal()).isEqualByComparingTo("3343.33");
		assertThat(summary.dailyAverageGrossKcal()).isEqualByComparingTo("478");

		// Modelo Completo (#251): gasto líquido (MET - 1)
		// Musculação: (5-1) * 85 * 1h * 6d = 2040.00; Cardio: (4-1) * 85 * (20/60) * 7d = 595.00
		// Total = 2635.00; média diária = 2635 / 7 = 376.43 -> 376
		assertThat(strength.weeklyNetKcal(weightKg)).isEqualByComparingTo("2040.00");
		assertThat(cardio.weeklyNetKcal(weightKg)).isEqualByComparingTo("595.00");
		assertThat(summary.weeklyNetKcal()).isEqualByComparingTo("2635.00");
		assertThat(summary.dailyAverageNetKcal()).isEqualByComparingTo("376");
	}

	@Test
	void supportsStretchingAndEmptyList() {
		ActivityEnergyExpenditure stretching = new ActivityEnergyExpenditure(
				ActivityEnergyExpenditure.Modality.STRETCHING,
				ActivityEnergyExpenditure.Modality.STRETCHING.defaultMet(), 15, 5);
		assertThat(stretching.weeklyGrossKcal(new BigDecimal("80"))).isEqualByComparingTo("250.00");
		assertThat(ActivityEnergyExpenditure.calculateWeekly(List.of(), new BigDecimal("80")))
				.isEqualTo(ActivityEnergyExpenditure.WeeklySummary.ZERO);
	}

	@Test
	void rejectsInvalidParameters() {
		assertThatThrownBy(() -> new ActivityEnergyExpenditure(
				ActivityEnergyExpenditure.Modality.STRENGTH, BigDecimal.ZERO, 60, 3))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ActivityEnergyExpenditure(
				ActivityEnergyExpenditure.Modality.STRENGTH, new BigDecimal("5"), 0, 3))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ActivityEnergyExpenditure(
				ActivityEnergyExpenditure.Modality.STRENGTH, new BigDecimal("5"), 60, 8))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
