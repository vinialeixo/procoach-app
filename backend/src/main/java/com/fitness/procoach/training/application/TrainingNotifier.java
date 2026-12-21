package com.fitness.procoach.training.application;

import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.model.TrainingPlan;
import com.fitness.procoach.training.domain.model.TrainingStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Publica eventos quando o coach publica um plano ou mexe em um treino que o atleta já enxerga
 * (ACTIVE). Treino em rascunho ou em revisão não é visível ao atleta, então não gera evento.
 */
@Component
public class TrainingNotifier {

	public static final String TYPE_TRAINING_CHANGED = "TRAINING_CHANGED";

	public static final String TYPE_PLAN_PUBLISHED = "TRAINING_PLAN_PUBLISHED";

	private final ApplicationEventPublisher eventPublisher;

	public TrainingNotifier(ApplicationEventPublisher eventPublisher) {
		this.eventPublisher = eventPublisher;
	}

	/** Plano publicado (v1 ativada ou nova versão ativada): o atleta passa a ver as sessões dele. */
	public void planPublished(TrainingPlan plan, String message) {
		eventPublisher.publishEvent(new TrainingPlanPublishedEvent(plan.getId(), plan.getAthleteId(), message));
	}

	public void trainingChanged(Training training, String message) {
		if (training.getStatus() != TrainingStatus.ACTIVE) {
			return;
		}
		eventPublisher.publishEvent(new ActiveTrainingChangedEvent(training.getId(), training.getAthleteId(), message));
	}
}
