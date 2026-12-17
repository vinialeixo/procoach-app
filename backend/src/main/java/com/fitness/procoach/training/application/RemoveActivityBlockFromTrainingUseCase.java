package com.fitness.procoach.training.application;

import java.util.UUID;

import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.training.domain.model.ActivityBlock;
import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.repository.TrainingRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Remove um bloco não-resistido (CARDIO ou STRETCHING) de uma sessão de treino (T-120 / #262).
 */
@Service
@Transactional
public class RemoveActivityBlockFromTrainingUseCase {

	private final TrainingRepository trainingRepository;

	private final TrainingOwnershipGuard ownershipGuard;

	private final AuditService auditService;

	private final TrainingNotifier notifier;

	public RemoveActivityBlockFromTrainingUseCase(TrainingRepository trainingRepository,
			TrainingOwnershipGuard ownershipGuard, AuditService auditService, TrainingNotifier notifier) {
		this.trainingRepository = trainingRepository;
		this.ownershipGuard = ownershipGuard;
		this.auditService = auditService;
		this.notifier = notifier;
	}

	public Training execute(UUID trainingId, UUID blockId, UUID userId) {
		Training training = this.trainingRepository.findById(trainingId)
			.orElseThrow(() -> new TrainingResourceNotFoundException("Training not found: " + trainingId));
		this.ownershipGuard.requireResourceOwnedByCoach(training.getAthleteId(), userId);

		ActivityBlock existing = training.getActivityBlocks()
			.stream()
			.filter(b -> b.getId().equals(blockId))
			.findFirst()
			.orElseThrow(() -> new TrainingResourceNotFoundException("Activity block not found: " + blockId));

		training.removeActivityBlock(blockId);
		Training saved = this.trainingRepository.save(training);

		this.auditService.record("Training", saved.getId(), saved.getAthleteId(), "TRAINING_ACTIVITY_BLOCK_REMOVED",
				userId, AuditData.of("blockId", existing.getId(), "type", existing.getType()));
		this.notifier.trainingChanged(saved,
				"Seu coach removeu um bloco de " + existing.getType().name().toLowerCase() + " do treino \""
						+ saved.getName() + "\".");
		return saved;
	}

}
