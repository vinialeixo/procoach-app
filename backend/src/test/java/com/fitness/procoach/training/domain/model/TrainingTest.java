package com.fitness.procoach.training.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TrainingTest {

	private UUID periodizationId;

	private UUID planId;

	private UUID athleteId;

	private UUID coachId;

	@BeforeEach
	void setUp() {
		this.periodizationId = UUID.randomUUID();
		this.planId = UUID.randomUUID();
		this.athleteId = UUID.randomUUID();
		this.coachId = UUID.randomUUID();
	}

	@Test
	void createsTrainingLinkedToPeriodization() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", "Peito/Tríceps",
				1, 1);

		assertThat(t.getId()).isNotNull();
		assertThat(t.getPeriodizationId()).isEqualTo(this.periodizationId);
		assertThat(t.getAthleteId()).isEqualTo(this.athleteId);
		assertThat(t.getCoachId()).isEqualTo(this.coachId);
		assertThat(t.getStatus()).isEqualTo(TrainingStatus.DRAFT);
		assertThat(t.isDeleted()).isFalse();
		assertThat(t.getExercises()).isEmpty();
	}

	@Test
	void rejectsNullPeriodizationId() {
		assertThatThrownBy(
				() -> Training.create(null, this.planId, this.athleteId, this.coachId, "Treino", null, 1, 1))
			.isInstanceOf(NullPointerException.class)
			.hasMessageContaining("periodizationId must not be null");
	}

	@Test
	void rejectsNullAthleteId() {
		assertThatThrownBy(
				() -> Training.create(this.periodizationId, this.planId, null, this.coachId, "Treino", null, 1, 1))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void rejectsBlankName() {
		assertThatThrownBy(
				() -> Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "  ", null, 1, 1))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("name must not be blank");
	}

	@Test
	void addsExerciseToTraining() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		ExercisePrescription ex = createPrescription("Supino", 0);

		t.addExercise(ex);

		assertThat(t.getExercises()).hasSize(1);
		assertThat(t.getExercises().get(0).getExerciseName()).isEqualTo("Supino");
	}

	@Test
	void removesExerciseFromTraining() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		ExercisePrescription ex = createPrescription("Supino", 0);
		t.addExercise(ex);

		t.removeExercise(ex.getId());

		assertThat(t.getExercises()).isEmpty();
	}

	@Test
	void rejectsRemovingNonExistentExercise() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);

		assertThatThrownBy(() -> t.removeExercise(UUID.randomUUID()))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Exercise prescription not found");
	}

	@Test
	void reordersExercises() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		ExercisePrescription ex1 = createPrescription("Supino", 0);
		ExercisePrescription ex2 = createPrescription("Crucifixo", 1);
		ExercisePrescription ex3 = createPrescription("Crossover", 2);
		t.addExercise(ex1);
		t.addExercise(ex2);
		t.addExercise(ex3);

		t.reorderExercises(List.of(ex3.getId(), ex1.getId(), ex2.getId()));

		assertThat(t.getExercises()).extracting(ExercisePrescription::getExerciseName)
			.containsExactly("Crossover", "Supino", "Crucifixo");
		assertThat(t.getExercises()).extracting(ExercisePrescription::getOrderIndex)
			.containsExactly(0, 1, 2);
	}

	@Test
	void rejectsReorderWithWrongSize() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.addExercise(createPrescription("Supino", 0));

		assertThatThrownBy(() -> t.reorderExercises(List.of(UUID.randomUUID(), UUID.randomUUID())))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("same prescriptions");
	}

	@Test
	void rejectsReorderWithUnknownId() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.addExercise(createPrescription("Supino", 0));

		assertThatThrownBy(() -> t.reorderExercises(List.of(UUID.randomUUID())))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Prescription not found");
	}

	@Test
	void transitionsStatusDraftToInReview() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);

		t.transitionTo(TrainingStatus.IN_REVIEW);

		assertThat(t.getStatus()).isEqualTo(TrainingStatus.IN_REVIEW);
	}

	@Test
	void transitionsFullFlow() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);

		t.transitionTo(TrainingStatus.IN_REVIEW);
		t.transitionTo(TrainingStatus.ACTIVE);
		t.transitionTo(TrainingStatus.FINISHED);

		assertThat(t.getStatus()).isEqualTo(TrainingStatus.FINISHED);
	}

	@Test
	void rejectsInvalidTransitionDraftToActive() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);

		assertThatThrownBy(() -> t.transitionTo(TrainingStatus.ACTIVE))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Invalid status transition");
	}

	@Test
	void rejectsInvalidTransitionDraftToFinished() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);

		assertThatThrownBy(() -> t.transitionTo(TrainingStatus.FINISHED))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Invalid status transition");
	}

	@Test
	void rejectsTransitionFromFinished() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.transitionTo(TrainingStatus.IN_REVIEW);
		t.transitionTo(TrainingStatus.ACTIVE);
		t.transitionTo(TrainingStatus.FINISHED);

		assertThatThrownBy(() -> t.transitionTo(TrainingStatus.DRAFT))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Invalid status transition");
	}

	@Test
	void blocksEditWhenActive() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.transitionTo(TrainingStatus.IN_REVIEW);
		t.transitionTo(TrainingStatus.ACTIVE);

		assertThatThrownBy(() -> t.addExercise(createPrescription("Supino", 0)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("DRAFT or IN_REVIEW");
	}

	@Test
	void blocksEditWhenFinished() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.transitionTo(TrainingStatus.IN_REVIEW);
		t.transitionTo(TrainingStatus.ACTIVE);
		t.transitionTo(TrainingStatus.FINISHED);

		assertThatThrownBy(() -> t.addExercise(createPrescription("Supino", 0)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("DRAFT or IN_REVIEW");
	}

	@Test
	void blocksEditWhenSuperseded() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.transitionTo(TrainingStatus.IN_REVIEW);
		t.transitionTo(TrainingStatus.ACTIVE);
		t.transitionTo(TrainingStatus.SUPERSEDED);

		assertThatThrownBy(() -> t.addExercise(createPrescription("Supino", 0)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("DRAFT or IN_REVIEW");
	}

	@Test
	void allowsEditInReview() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.transitionTo(TrainingStatus.IN_REVIEW);

		t.addExercise(createPrescription("Supino", 0));

		assertThat(t.getExercises()).hasSize(1);
	}

	@Test
	void softDeletesTraining() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);

		t.softDelete();

		assertThat(t.isDeleted()).isTrue();
		assertThat(t.getDeletedAt()).isNotNull();
	}

	@Test
	void rejectsOperationOnSoftDeletedTraining() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.softDelete();

		assertThatThrownBy(() -> t.addExercise(createPrescription("Supino", 0)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("soft-deleted");

		assertThatThrownBy(() -> t.transitionTo(TrainingStatus.IN_REVIEW))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("soft-deleted");
	}

	@Test
	void updatesDetails() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);

		t.updateDetails("Treino A v2", "Atualizado", 2, 3);

		assertThat(t.getName()).isEqualTo("Treino A v2");
		assertThat(t.getDescription()).isEqualTo("Atualizado");
		assertThat(t.getWeekNumber()).isEqualTo(2);
		assertThat(t.getDayOfWeek()).isEqualTo(3);
	}

	private ExercisePrescription createPrescription(String name, int orderIndex) {
		return ExercisePrescription.create(UUID.randomUUID(), name, false, orderIndex, 3, 10, new BigDecimal("60"),
				IntensityType.RPE, new BigDecimal("7.5"), 90, null);
	}

	// ---- editar prescrição (T-068) ----

	private Training trainingWith(ExercisePrescription... prescriptions) {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		for (ExercisePrescription p : prescriptions) {
			t.addExercise(p);
		}
		return t;
	}

	private static void update(Training t, ExercisePrescription target, UUID exerciseId, int sets, int reps) {
		t.updateExercise(target.getId(), exerciseId, "Supino", sets, reps, new BigDecimal("62.5"), IntensityType.RPE,
				new BigDecimal("8.5"), 120, "obs");
	}

	@Test
	void updatesPrescriptionKeepingIdAndPosition() {
		ExercisePrescription first = createPrescription("Supino", 0);
		ExercisePrescription second = createPrescription("Agachamento", 1);
		Training t = trainingWith(first, second);

		update(t, second, null, 5, 12);

		ExercisePrescription updated = t.getExercises().get(1);
		assertThat(updated.getId()).isEqualTo(second.getId());
		assertThat(updated.getOrderIndex()).isEqualTo(1);
		assertThat(updated.getSets()).isEqualTo(5);
		assertThat(updated.getRepetitions()).isEqualTo(12);
		assertThat(updated.getLoad()).isEqualByComparingTo("62.5");
		assertThat(updated.getRestSeconds()).isEqualTo(120);
		assertThat(updated.getNotes()).isEqualTo("obs");
		assertThat(t.getExercises().get(0)).isSameAs(first);
	}

	@Test
	void updateBlockedWhenActive() {
		ExercisePrescription ex = createPrescription("Supino", 0);
		Training t = trainingWith(ex);
		t.transitionTo(TrainingStatus.IN_REVIEW);
		t.transitionTo(TrainingStatus.ACTIVE);

		assertThatThrownBy(() -> update(t, ex, null, 6, 8))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("DRAFT or IN_REVIEW");
	}

	@Test
	void updateBlockedWhenFinished() {
		ExercisePrescription ex = createPrescription("Supino", 0);
		Training t = trainingWith(ex);
		t.transitionTo(TrainingStatus.IN_REVIEW);
		t.transitionTo(TrainingStatus.ACTIVE);
		t.transitionTo(TrainingStatus.FINISHED);

		assertThatThrownBy(() -> update(t, ex, null, 6, 8)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void updateOfUnknownPrescriptionIsRejected() {
		Training t = trainingWith(createPrescription("Supino", 0));

		assertThatThrownBy(() -> t.updateExercise(UUID.randomUUID(), null, "Supino", 4, 10, new BigDecimal("60"),
				IntensityType.RPE, new BigDecimal("8"), 90, null)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void invalidValuesAreRejectedAndLeavePrescriptionUntouched() {
		ExercisePrescription ex = createPrescription("Supino", 0);
		Training t = trainingWith(ex);

		assertThatThrownBy(() -> update(t, ex, null, 0, 10)).isInstanceOf(IllegalArgumentException.class);

		assertThat(t.getExercises().get(0)).isSameAs(ex);
	}

	@Test
	void libraryExerciseCanSwitchToAnotherVersionAndNullKeepsTheCurrent() {
		UUID v1 = UUID.randomUUID();
		UUID v2 = UUID.randomUUID();
		ExercisePrescription ex = ExercisePrescription.create(v1, "Supino", false, 0, 4, 10, new BigDecimal("60"),
				IntensityType.RPE, new BigDecimal("8"), 90, null);
		Training t = trainingWith(ex);

		update(t, ex, null, 4, 10);
		assertThat(t.getExercises().get(0).getExerciseId()).isEqualTo(v1);

		update(t, ex, v2, 4, 10);
		assertThat(t.getExercises().get(0).getExerciseId()).isEqualTo(v2);
	}

	@Test
	void customExerciseAlwaysKeepsItsOwnId() {
		ExercisePrescription custom = ExercisePrescription.create(null, "Meu exercício", true, 0, 3, 12,
				new BigDecimal("20"), IntensityType.RPE, new BigDecimal("7"), 60, null);
		Training t = trainingWith(custom);

		update(t, custom, UUID.randomUUID(), 3, 12);

		assertThat(t.getExercises().get(0).getExerciseId()).isNull();
		assertThat(t.getExercises().get(0).isCustomExercise()).isTrue();
	}

	// ---- sessões ligadas à versão do plano (T-067) ----

	@Test
	void sessionBelongsToThePlanVersionItWasCreatedIn() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);

		assertThat(t.getPlanId()).isEqualTo(this.planId);
	}

	@Test
	void rejectsSessionWithoutPlan() {
		assertThatThrownBy(() -> Training.create(this.periodizationId, null, this.athleteId, this.coachId, "Treino A", null, 1, 1))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	void copyForNewPlanVersionKeepsDataAndExercisesWithNewIdsInDraft() {
		Training original = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", "desc", 2, 3);
		original.addExercise(createPrescription("Supino", 0));
		original.addExercise(createPrescription("Agachamento", 1));
		original.transitionTo(TrainingStatus.IN_REVIEW);
		original.transitionTo(TrainingStatus.ACTIVE);
		UUID newPlan = UUID.randomUUID();

		Training copy = original.copyForNewPlanVersion(newPlan);

		assertThat(copy.getId()).isNotEqualTo(original.getId());
		assertThat(copy.getPlanId()).isEqualTo(newPlan);
		assertThat(copy.getPeriodizationId()).isEqualTo(this.periodizationId);
		assertThat(copy.getName()).isEqualTo("Treino A");
		assertThat(copy.getWeekNumber()).isEqualTo(2);
		assertThat(copy.getDayOfWeek()).isEqualTo(3);
		assertThat(copy.getStatus()).isEqualTo(TrainingStatus.DRAFT);
		assertThat(copy.getExercises()).extracting(ExercisePrescription::getExerciseName).containsExactly("Supino", "Agachamento");
		assertThat(copy.getExercises()).extracting(ExercisePrescription::getId)
			.doesNotContainAnyElementsOf(original.getExercises().stream().map(ExercisePrescription::getId).toList());
		// A original não muda.
		assertThat(original.getPlanId()).isEqualTo(this.planId);
		assertThat(original.getStatus()).isEqualTo(TrainingStatus.ACTIVE);
		assertThat(original.getExercises()).hasSize(2);
	}

	@Test
	void editingTheCopyDoesNotChangeTheOriginal() {
		Training original = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		ExercisePrescription ex = createPrescription("Supino", 0);
		original.addExercise(ex);
		Training copy = original.copyForNewPlanVersion(UUID.randomUUID());

		copy.updateExercise(copy.getExercises().get(0).getId(), null, "Supino", 5, 12, new BigDecimal("70"),
				IntensityType.RPE, new BigDecimal("8"), 90, null);

		assertThat(original.getExercises().get(0).getSets()).isEqualTo(3);
		assertThat(copy.getExercises().get(0).getSets()).isEqualTo(5);
	}

	@Test
	void cannotCopyARemovedSession() {
		Training t = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "Treino A", null, 1, 1);
		t.softDelete();

		assertThatThrownBy(() -> t.copyForNewPlanVersion(UUID.randomUUID())).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void publishTakesDraftAndReviewToActive() {
		Training draft = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "A", null, 1, 1);
		Training review = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "B", null, 1, 2);
		review.transitionTo(TrainingStatus.IN_REVIEW);

		assertThat(draft.publish()).isTrue();
		assertThat(review.publish()).isTrue();

		assertThat(draft.getStatus()).isEqualTo(TrainingStatus.ACTIVE);
		assertThat(review.getStatus()).isEqualTo(TrainingStatus.ACTIVE);
	}

	@Test
	void publishLeavesActiveFinishedAndRemovedAsTheyAre() {
		Training active = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "A", null, 1, 1);
		active.publish();
		Training finished = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "B", null, 1, 2);
		finished.publish();
		finished.transitionTo(TrainingStatus.FINISHED);
		Training removed = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "C", null, 1, 3);
		removed.softDelete();

		assertThat(active.publish()).isFalse();
		assertThat(finished.publish()).isFalse();
		assertThat(removed.publish()).isFalse();
		assertThat(finished.getStatus()).isEqualTo(TrainingStatus.FINISHED);
	}

	@Test
	void supersedeIfActiveOnlyActsOnActiveSessions() {
		Training active = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "A", null, 1, 1);
		active.publish();
		Training draft = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "B", null, 1, 2);

		assertThat(active.supersedeIfActive()).isTrue();
		assertThat(draft.supersedeIfActive()).isFalse();

		assertThat(active.getStatus()).isEqualTo(TrainingStatus.SUPERSEDED);
		assertThat(draft.getStatus()).isEqualTo(TrainingStatus.DRAFT);
	}

	@Test
	void finishIfActiveOnlyActsOnActiveSessions() {
		Training active = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "A", null, 1, 1);
		active.publish();
		Training draft = Training.create(this.periodizationId, this.planId, this.athleteId, this.coachId, "B", null, 1, 2);

		assertThat(active.finishIfActive()).isTrue();
		assertThat(draft.finishIfActive()).isFalse();

		assertThat(active.getStatus()).isEqualTo(TrainingStatus.FINISHED);
		assertThat(draft.getStatus()).isEqualTo(TrainingStatus.DRAFT);
	}
}
