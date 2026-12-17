package com.fitness.procoach.training.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class MicrocycleAndWeeklySplitTest {

	@Test
	void periodizationAcceptsMicrocyclesAndWeeklySplitsIncludingGluteoMaximoEMedio() {
		Periodization p = Periodization.create(UUID.randomUUID(), UUID.randomUUID(), "Macrociclo 2026",
				"4 semanas", LocalDate.of(2026, 1, 5), LocalDate.of(2026, 2, 1));

		assertThat(p.totalWeeks()).isEqualTo(4);

		p.updateMicrocycles(List.of(
				new Microcycle(2, MicrocycleType.SHOCK, "Sobrecarga"),
				new Microcycle(1, MicrocycleType.BASE, "Adaptacao"),
				new Microcycle(3, MicrocycleType.DELOAD, "Reducao de volume"),
				new Microcycle(4, MicrocycleType.REGENERATIVE, "Recuperacao")));

		assertThat(p.getMicrocycles()).extracting(Microcycle::weekNumber).containsExactly(1, 2, 3, 4);
		assertThat(p.getMicrocycles()).extracting(Microcycle::type)
			.containsExactly(MicrocycleType.BASE, MicrocycleType.SHOCK, MicrocycleType.DELOAD,
					MicrocycleType.REGENERATIVE);

		p.updateWeeklySplits(List.of(
				new WeeklySplit(3, "Descanso", List.of(), true),
				new WeeklySplit(1, "Inferiores A",
						List.of(SplitMuscleGroup.QUADRICEPS, SplitMuscleGroup.GLUTEO_MAXIMO,
								SplitMuscleGroup.GLUTEO_MEDIO),
						false)));

		assertThat(p.getWeeklySplits()).extracting(WeeklySplit::dayOfWeek).containsExactly(1, 3);
		assertThat(p.getWeeklySplits().get(0).muscleGroups())
			.containsExactly(SplitMuscleGroup.QUADRICEPS, SplitMuscleGroup.GLUTEO_MAXIMO,
					SplitMuscleGroup.GLUTEO_MEDIO);
		assertThat(p.getWeeklySplits().get(1).restDay()).isTrue();
	}

	@Test
	void rejectsDuplicateMicrocycleWeekAndDuplicateSplitDayAndRestDayWithMuscles() {
		Periodization p = Periodization.create(UUID.randomUUID(), UUID.randomUUID(), "Macro", null,
				LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 28));

		assertThatThrownBy(() -> p.updateMicrocycles(List.of(
				new Microcycle(1, MicrocycleType.BASE, null),
				new Microcycle(1, MicrocycleType.SHOCK, null))))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Duplicate microcycle weekNumber");

		assertThatThrownBy(() -> p.updateWeeklySplits(List.of(
				new WeeklySplit(1, "A", List.of(SplitMuscleGroup.PEITO), false),
				new WeeklySplit(1, "B", List.of(SplitMuscleGroup.COSTAS), false))))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Duplicate weeklySplit dayOfWeek");

		assertThatThrownBy(() -> new WeeklySplit(7, "Off", List.of(SplitMuscleGroup.CARDIO), true))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("restDay");
	}

	@Test
	void templateTrainingInstantiatesForWeekCopyingPrescriptionsWithNewIds() {
		UUID periodizationId = UUID.randomUUID();
		UUID planId = UUID.randomUUID();
		UUID athleteId = UUID.randomUUID();
		UUID coachId = UUID.randomUUID();

		Training template = Training.createTemplate(periodizationId, planId, athleteId, coachId,
				"Treino A - Gluteos", "Foco gluteo maximo e medio", 1);
		assertThat(template.isTemplate()).isTrue();
		assertThat(template.getWeekNumber()).isEqualTo(0);

		ExercisePrescription ex = new ExercisePrescription(UUID.randomUUID(), UUID.randomUUID(), "Elevacao Pelvica",
				false, 0, 4, 10, new BigDecimal("80.00"), IntensityType.RPE, new BigDecimal("8.5"), 90, null);
		template.addExercise(ex);

		Training week2 = template.instantiateForWeek(2);
		assertThat(week2.isTemplate()).isFalse();
		assertThat(week2.getTemplateTrainingId()).isEqualTo(template.getId());
		assertThat(week2.getWeekNumber()).isEqualTo(2);
		assertThat(week2.getDayOfWeek()).isEqualTo(1);
		assertThat(week2.getStatus()).isEqualTo(TrainingStatus.DRAFT);
		assertThat(week2.getExercises()).hasSize(1);
		assertThat(week2.getExercises().get(0).getId()).isNotEqualTo(ex.getId());
		assertThat(week2.getExercises().get(0).getExerciseName()).isEqualTo("Elevacao Pelvica");

		assertThatThrownBy(() -> week2.instantiateForWeek(3))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Only template trainings");
	}

}
