package com.fitness.procoach.training.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fitness.procoach.library.application.ExerciseApplicationService;
import com.fitness.procoach.training.domain.model.ExercisePrescription;
import com.fitness.procoach.training.domain.model.IntensityType;
import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.repository.PeriodizationRepository;
import com.fitness.procoach.training.domain.repository.TrainingPlanRepository;
import com.fitness.procoach.training.domain.repository.TrainingRepository;

import org.junit.jupiter.api.Test;

class TrainingWeeklyVolumeQueryTest {

	@Test
	void calculatesEffectiveWeeklySetsPerMuscleGroup() {
		TrainingRepository trainingRepo = mock(TrainingRepository.class);
		TrainingPlanRepository planRepo = mock(TrainingPlanRepository.class);
		PeriodizationRepository periodizationRepo = mock(PeriodizationRepository.class);
		TrainingOwnershipGuard guard = mock(TrainingOwnershipGuard.class);
		ExerciseApplicationService exerciseService = mock(ExerciseApplicationService.class);

		TrainingQueryService service = new TrainingQueryService(trainingRepo, planRepo, periodizationRepo, guard,
				exerciseService);

		UUID planId = UUID.randomUUID();
		UUID periodizationId = UUID.randomUUID();
		UUID athleteId = UUID.randomUUID();
		UUID coachId = UUID.randomUUID();
		UUID benchId = UUID.randomUUID();
		UUID flyId = UUID.randomUUID();

		Training day1 = Training.create(periodizationId, planId, athleteId, coachId, "Treino A", null, 1, 1);
		day1.addExercise(ExercisePrescription.create(benchId, "Supino reto", false, 0, 4, 10,
				new BigDecimal("80"), IntensityType.RPE, new BigDecimal("8"), 90, null));

		Training day3 = Training.create(periodizationId, planId, athleteId, coachId, "Treino B", null, 1, 3);
		day3.addExercise(ExercisePrescription.create(flyId, "Crucifixo", false, 0, 3, 12,
				new BigDecimal("16"), IntensityType.RPE, new BigDecimal("8"), 60, null));

		// Semana 2 não deve ser somada quando weekNumber é omitido (usa primeira semana)
		Training week2 = Training.create(periodizationId, planId, athleteId, coachId, "Treino A", null, 2, 1);
		week2.addExercise(ExercisePrescription.create(benchId, "Supino reto", false, 0, 4, 10,
				new BigDecimal("80"), IntensityType.RPE, new BigDecimal("8"), 90, null));

		when(trainingRepo.findByPlanIdAndDeletedFalse(planId)).thenReturn(List.of(day1, day3, week2));
		when(exerciseService.muscleGroupsByExerciseIds(anyCollection())).thenReturn(Map.of(
				benchId, List.of("CHEST", "TRICEPS"),
				flyId, List.of("CHEST")));

		TrainingQueryService.WeeklyVolumeSummary summary = service.calculateWeeklyVolume(planId, null);

		assertThat(summary.weekNumber()).isEqualTo(1);
		assertThat(summary.sessionCount()).isEqualTo(2);
		assertThat(summary.totalEffectiveSets()).isEqualTo(7);
		assertThat(summary.setsByMuscleGroup()).containsEntry("CHEST", 7).containsEntry("TRICEPS", 4);
	}

}
