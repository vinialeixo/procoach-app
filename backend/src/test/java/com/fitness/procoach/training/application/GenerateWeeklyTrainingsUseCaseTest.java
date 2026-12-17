package com.fitness.procoach.training.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.training.domain.model.Periodization;
import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.model.TrainingPlan;
import com.fitness.procoach.training.domain.repository.PeriodizationRepository;
import com.fitness.procoach.training.domain.repository.TrainingPlanRepository;
import com.fitness.procoach.training.domain.repository.TrainingRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GenerateWeeklyTrainingsUseCaseTest {

	private TrainingPlanRepository planRepository;
	private PeriodizationRepository periodizationRepository;
	private TrainingRepository trainingRepository;
	private TrainingOwnershipGuard ownershipGuard;
	private AuditService auditService;
	private GenerateWeeklyTrainingsUseCase useCase;

	@BeforeEach
	void setUp() {
		this.planRepository = mock(TrainingPlanRepository.class);
		this.periodizationRepository = mock(PeriodizationRepository.class);
		this.trainingRepository = mock(TrainingRepository.class);
		this.ownershipGuard = mock(TrainingOwnershipGuard.class);
		this.auditService = mock(AuditService.class);
		this.useCase = new GenerateWeeklyTrainingsUseCase(this.planRepository, this.periodizationRepository,
				this.trainingRepository, this.ownershipGuard, this.auditService);
	}

	@Test
	void generatesWeeksFromTemplatesAndSkipsAlreadyExistingSlots() {
		UUID athleteId = UUID.randomUUID();
		UUID coachId = UUID.randomUUID();
		UUID userId = UUID.randomUUID();

		Periodization periodization = Periodization.create(athleteId, coachId, "Macro", null,
				LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 18)); // 2 weeks
		TrainingPlan plan = TrainingPlan.create(athleteId, coachId, periodization.getId(), "Plano v1", null);
		Training templateA = Training.createTemplate(periodization.getId(), plan.getId(), athleteId, coachId,
				"Treino A", null, 1);
		Training existingWeek1A = templateA.instantiateForWeek(1);

		when(this.planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
		when(this.periodizationRepository.findById(periodization.getId())).thenReturn(Optional.of(periodization));
		when(this.trainingRepository.findByPlanIdAndDeletedFalse(plan.getId()))
			.thenReturn(List.of(templateA, existingWeek1A));
		when(this.trainingRepository.save(any(Training.class))).thenAnswer(inv -> inv.getArgument(0));

		List<Training> generated = this.useCase.execute(plan.getId(), userId, null, null);

		// Week 1 already existed, so only week 2 is generated
		assertThat(generated).hasSize(1);
		assertThat(generated.get(0).getWeekNumber()).isEqualTo(2);
		assertThat(generated.get(0).getTemplateTrainingId()).isEqualTo(templateA.getId());
		verify(this.auditService).record(eq("TrainingPlan"), eq(plan.getId()), eq(athleteId),
				eq("TRAINING_WEEKS_GENERATED"), eq(userId), any());
	}

	@Test
	void rejectsWhenNoTemplateSessionsExist() {
		UUID athleteId = UUID.randomUUID();
		UUID coachId = UUID.randomUUID();
		Periodization periodization = Periodization.create(athleteId, coachId, "Macro", null,
				LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 18));
		TrainingPlan plan = TrainingPlan.create(athleteId, coachId, periodization.getId(), "Plano v1", null);

		when(this.planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
		when(this.periodizationRepository.findById(periodization.getId())).thenReturn(Optional.of(periodization));
		when(this.trainingRepository.findByPlanIdAndDeletedFalse(plan.getId())).thenReturn(List.of());

		assertThatThrownBy(() -> this.useCase.execute(plan.getId(), UUID.randomUUID(), 1, 2))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("No template sessions found");
	}

}
