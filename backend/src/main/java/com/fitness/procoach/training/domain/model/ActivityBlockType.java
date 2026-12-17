package com.fitness.procoach.training.domain.model;

import java.math.BigDecimal;

/**
 * Tipo de bloco não-resistido em uma sessão de treino (T-120 / #262).
 */
public enum ActivityBlockType {

	CARDIO(ActivityEnergyExpenditure.Modality.CARDIO),
	STRETCHING(ActivityEnergyExpenditure.Modality.STRETCHING);

	private final ActivityEnergyExpenditure.Modality modality;

	ActivityBlockType(ActivityEnergyExpenditure.Modality modality) {
		this.modality = modality;
	}

	public ActivityEnergyExpenditure.Modality toModality() {
		return this.modality;
	}

	public BigDecimal defaultMet() {
		return this.modality.defaultMet();
	}

}
