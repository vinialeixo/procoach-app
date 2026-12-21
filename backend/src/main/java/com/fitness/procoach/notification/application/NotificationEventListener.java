package com.fitness.procoach.notification.application;

import com.fitness.procoach.nutrition.application.DietApprovedEvent;
import com.fitness.procoach.training.application.ActiveTrainingChangedEvent;
import com.fitness.procoach.training.application.TrainingPlanPublishedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Consome eventos de domínio publicados por outros módulos via Spring Modulith Event Publication
 * Registry, desacoplando {@code nutrition} e {@code training} de {@link NotificationService}.
 */
@Component
class NotificationEventListener {

	static final String TYPE_DIET_APPROVED = "DIET_APPROVED";

	static final String TYPE_TRAINING_CHANGED = "TRAINING_CHANGED";

	static final String TYPE_PLAN_PUBLISHED = "TRAINING_PLAN_PUBLISHED";

	private final NotificationService notificationService;

	NotificationEventListener(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@ApplicationModuleListener
	void on(DietApprovedEvent event) {
		String message = event.version() > 1
				? "Seu coach atualizou sua dieta (versão " + event.version() + "). Confira as novas metas."
				: "Sua dieta está disponível.";
		notificationService.notifyAthlete(event.athleteId(), TYPE_DIET_APPROVED, message, "Diet", event.dietId());
	}

	@ApplicationModuleListener
	void on(TrainingPlanPublishedEvent event) {
		notificationService.notifyAthlete(event.athleteId(), TYPE_PLAN_PUBLISHED, event.message(), "TrainingPlan",
				event.trainingPlanId());
	}

	@ApplicationModuleListener
	void on(ActiveTrainingChangedEvent event) {
		notificationService.notifyAthlete(event.athleteId(), TYPE_TRAINING_CHANGED, event.message(), "Training",
				event.trainingId());
	}
}
