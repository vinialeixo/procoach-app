package com.fitness.procoach.training.application;

import java.math.BigDecimal;
import java.util.UUID;

import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.training.domain.model.ActivityBlock;
import com.fitness.procoach.training.domain.model.ActivityBlockType;
import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.repository.TrainingRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adiciona um bloco não-resistido (CARDIO ou STRETCHING) a uma sessão de treino (T-120 / #262).
 */
@Service
@Transactional
public class AddActivityBlockToTrainingUseCase {

	private final TrainingRepository trainingRepository;

	private final TrainingOwnershipGuard ownershipGuard;

	private final AuditService auditService;

	private final TrainingNotifier notifier;

	public AddActivityBlockToTrainingUseCase(TrainingRepository trainingRepository,
			TrainingOwnershipGuard ownershipGuard, AuditService auditService, TrainingNotifier notifier) {
		this.trainingRepository = trainingRepository;
		this.ownershipGuard = ownershipGuard;
		this.auditService = auditService;
		this.notifier = notifier;
	}

	public Training execute(UUID trainingId, UUID userId, ActivityBlockType type, String description,
			int durationSeconds, BigDecimal met, int orderIndex) {
		Training training = this.trainingRepository.findById(trainingId)
			.orElseThrow(() -> new TrainingResourceNotFoundException("Training not found: " + trainingId));
		this.ownershipGuard.requireResourceOwnedByCoach(training.getAthleteId(), userId);

		ActivityBlock block = ActivityBlock.create(type, description, durationSeconds, met, orderIndex);
		training.addActivityBlock(block);
		Training saved = this.trainingRepository.save(training);

		this.auditService.record("Training", saved.getId(), saved.getAthleteId(), "TRAINING_ACTIVITY_BLOCK_ADDED",
				userId, AuditData.of("blockId", block.getId(), "type", block.getType(), "durationSeconds",
						block.getDurationSeconds(), "met", block.getMet()));
		this.notifier.trainingChanged(saved,
				"Seu coach adicionou um bloco de " + block.getType().name().toLowerCase() + " ao treino \""
						+ saved.getName() + "\".");
		return saved;
	}

}
