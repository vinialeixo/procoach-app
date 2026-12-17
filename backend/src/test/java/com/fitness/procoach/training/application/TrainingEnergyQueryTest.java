package com.fitness.procoach.training.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.procoach.training.domain.model.ActivityBlock;
import com.fitness.procoach.training.domain.model.ActivityBlockType;
import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.model.TrainingPlan;
import com.fitness.procoach.training.domain.repository.TrainingPlanRepository;
import com.fitness.procoach.training.domain.repository.TrainingRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class TrainingEnergyQueryTest {

	@Test
	void estimatesWeeklyAndDailyExpenditureFromLatestTrainingPlan() {
		TrainingPlanRepository planRepo = mock(TrainingPlanRepository.class);
		TrainingRepository trainingRepo = mock(TrainingRepository.class);
		TrainingEnergyQuery query = new TrainingEnergyQuery(planRepo, trainingRepo);

		UUID athleteId = UUID.randomUUID();
		UUID coachId = UUID.randomUUID();
		UUID periodizationId = UUID.randomUUID();
		TrainingPlan plan = TrainingPlan.create(athleteId, coachId, periodizationId, "Hipertrofia", null);

		List<Training> sessions = IntStream.rangeClosed(1, 6)
				.mapToObj(day -> Training.create(periodizationId, plan.getId(), athleteId, coachId,
						"Treino " + day, null, 1, day))
				.toList();

		when(planRepo.findLatestVersionByAthleteId(athleteId)).thenReturn(Optional.of(plan));
		when(trainingRepo.findByPlanIdAndDeletedFalse(plan.getId())).thenReturn(sessions);

		TrainingEnergyQuery.TrainingEnergySummary summary = query.estimateForAthlete(athleteId, new BigDecimal("85"));

		assertThat(summary.weeklyGrossKcal()).isEqualByComparingTo("2550.00");
		assertThat(summary.dailyAverageGrossKcal()).isEqualByComparingTo("364");
		assertThat(summary.weeklyNetKcal()).isEqualByComparingTo("2040.00");
		assertThat(summary.dailyAverageNetKcal()).isEqualByComparingTo("291");
	}

	@Test
	void returnsZeroWhenAthleteHasNoTrainingPlan() {
		TrainingPlanRepository planRepo = mock(TrainingPlanRepository.class);
		TrainingRepository trainingRepo = mock(TrainingRepository.class);
		TrainingEnergyQuery query = new TrainingEnergyQuery(planRepo, trainingRepo);

		UUID athleteId = UUID.randomUUID();
		when(planRepo.findLatestVersionByAthleteId(athleteId)).thenReturn(Optional.empty());

		assertThat(query.estimateForAthlete(athleteId, new BigDecimal("85")))
				.isEqualTo(TrainingEnergyQuery.TrainingEnergySummary.ZERO);
	}

	@Test
	void includesCardioAndStretchingActivityBlocksInWeeklyMetCalculation() {
		TrainingPlanRepository planRepo = mock(TrainingPlanRepository.class);
		TrainingRepository trainingRepo = mock(TrainingRepository.class);
		TrainingEnergyQuery query = new TrainingEnergyQuery(planRepo, trainingRepo);

		UUID athleteId = UUID.randomUUID();
		UUID coachId = UUID.randomUUID();
		UUID periodizationId = UUID.randomUUID();
		TrainingPlan plan = TrainingPlan.create(athleteId, coachId, periodizationId, "Hipertrofia", null);

		Training day1 = Training.create(periodizationId, plan.getId(), athleteId, coachId, "Treino A", null, 1, 1);
		// 30 min cardio @ MET 6.0 -> gross: 6.0 * 80 * 0.5 = 240 kcal; net: 5.0 * 80 * 0.5 = 200 kcal
		day1.addActivityBlock(ActivityBlock.create(ActivityBlockType.CARDIO, "Esteira", 1800, new BigDecimal("6.0"), 0));
		// 30 min stretching @ default MET 2.5 -> gross: 2.5 * 80 * 0.5 = 100 kcal; net: 1.5 * 80 * 0.5 = 60 kcal
		day1.addActivityBlock(ActivityBlock.create(ActivityBlockType.STRETCHING, "Alongamento", 1800, null, 1));

		// Strength: 1 day @ 60 min @ MET 5.0 -> gross: 5.0 * 80 * 1 = 400 kcal; net: 4.0 * 80 * 1 = 320 kcal
		// Total expected: gross = 400 + 240 + 100 = 740.00; net = 320 + 200 + 60 = 580.00
		when(planRepo.findLatestVersionByAthleteId(athleteId)).thenReturn(Optional.of(plan));
		when(trainingRepo.findByPlanIdAndDeletedFalse(plan.getId())).thenReturn(List.of(day1));

		TrainingEnergyQuery.TrainingEnergySummary summary = query.estimateForAthlete(athleteId, new BigDecimal("80"));

		assertThat(summary.weeklyGrossKcal()).isEqualByComparingTo("740.00");
		assertThat(summary.weeklyNetKcal()).isEqualByComparingTo("580.00");
	}
}
