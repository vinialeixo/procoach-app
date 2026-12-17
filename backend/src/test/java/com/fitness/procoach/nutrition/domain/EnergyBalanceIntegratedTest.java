package com.fitness.procoach.nutrition.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class EnergyBalanceIntegratedTest {

	@Test
	void computesCompleteModelDecompositionWithTrainingExpenditure() {
		// TMB = 1800, NEAT factor 1.2 -> baseGet = 2160 (NEAT = 360), TEF = 0, training = 291 -> GET = 2451
		EnergyBalance balance = EnergyBalanceCalculator.calculate(
				2100.0,
				new BigDecimal("1800"),
				new BigDecimal("2160"),
				BigDecimal.ZERO,
				new BigDecimal("291"));

		assertThat(balance.tmbKcal()).isEqualByComparingTo("1800");
		assertThat(balance.neatKcal()).isEqualByComparingTo("360");
		assertThat(balance.tefKcal()).isEqualByComparingTo("0");
		assertThat(balance.trainingKcal()).isEqualByComparingTo("291");
		assertThat(balance.getKcal()).isEqualByComparingTo("2451");
		assertThat(balance.balanceKcal()).isEqualByComparingTo("-351");
		assertThat(balance.classification()).isEqualTo(EnergyBalance.Classification.DEFICIT);
	}
}
