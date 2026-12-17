package com.fitness.procoach.training.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class TrainingAdvancedPrescriptionAndBlocksTest {

	@Test
	void createsPrescriptionWithRepRangeTempoAndTechnique() {
		ExercisePrescription prescription = ExercisePrescription.create(
				UUID.randomUUID(), "Elevação lateral", false, 0, 4, 0,
				12, 15, "3-0-1-0", TrainingTechnique.DROP_SET,
				new BigDecimal("12.0"), IntensityType.RPE, new BigDecimal("8.5"), 60, "Controlar excêntrica");

		assertThat(prescription.getRepetitions()).isEqualTo(12);
		assertThat(prescription.getRepsMin()).isEqualTo(12);
		assertThat(prescription.getRepsMax()).isEqualTo(15);
		assertThat(prescription.getTempo()).isEqualTo("3-0-1-0");
		assertThat(prescription.getTechnique()).isEqualTo(TrainingTechnique.DROP_SET);
	}

	@Test
	void rejectsInvalidRepRange() {
		assertThatThrownBy(() -> ExercisePrescription.create(
				UUID.randomUUID(), "Supino", false, 0, 4, 10,
				15, 12, null, null,
				new BigDecimal("60"), IntensityType.RPE, new BigDecimal("8"), 90, null))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("repsMax");

		assertThatThrownBy(() -> ExercisePrescription.create(
				UUID.randomUUID(), "Supino", false, 0, 4, 10,
				12, null, null, null,
				new BigDecimal("60"), IntensityType.RPE, new BigDecimal("8"), 90, null))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("repsMin and repsMax");
	}

	@Test
	void addsRemovesAndCopiesActivityBlocks() {
		UUID periodizationId = UUID.randomUUID();
		UUID planId = UUID.randomUUID();
		UUID athleteId = UUID.randomUUID();
		UUID coachId = UUID.randomUUID();

		Training template = Training.createTemplate(periodizationId, planId, athleteId, coachId,
				"Treino A", null, 1);

		ActivityBlock cardio = ActivityBlock.create(ActivityBlockType.CARDIO, "Esteira inclinação 8%", 1800,
				new BigDecimal("6.0"), 0);
		ActivityBlock stretching = ActivityBlock.create(ActivityBlockType.STRETCHING, "Alongamento posterior", 600,
				null, 1);

		assertThat(stretching.getMet()).isEqualByComparingTo("2.5");
		assertThat(cardio.durationMinutesRounded()).isEqualTo(30);

		template.addActivityBlock(stretching);
		template.addActivityBlock(cardio);

		assertThat(template.getActivityBlocks()).extracting(ActivityBlock::getType)
			.containsExactly(ActivityBlockType.CARDIO, ActivityBlockType.STRETCHING);

		Training week1 = template.instantiateForWeek(1);
		assertThat(week1.getActivityBlocks()).hasSize(2);
		assertThat(week1.getActivityBlocks().get(0).getId()).isNotEqualTo(cardio.getId());

		Training copied = week1.copyForNewPlanVersion(UUID.randomUUID());
		assertThat(copied.getActivityBlocks()).hasSize(2);

		week1.removeActivityBlock(week1.getActivityBlocks().get(0).getId());
		assertThat(week1.getActivityBlocks()).hasSize(1);
	}

}
