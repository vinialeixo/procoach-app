package com.fitness.procoach.athlete.infrastructure;

import com.fitness.procoach.athlete.application.AthleteAccessInfoProvider;
import com.fitness.procoach.athlete.application.AthleteAccessService;
import com.fitness.procoach.athlete.application.AthleteApplicationService;
import com.fitness.procoach.athlete.application.AthleteAssessmentSummaryProvider;
import com.fitness.procoach.athlete.application.AthleteDietSummaryProvider;
import com.fitness.procoach.athlete.application.AthleteTrainingPlanSummaryProvider;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.athlete.domain.AthleteRepository;
import com.fitness.procoach.coach.application.CoachApplicationService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração do módulo athlete: expõe os application services como beans Spring.
 */
@Configuration
public class AthleteConfiguration {

	@Bean
	public AthleteApplicationService athleteApplicationService(AthleteRepository repository,
			CoachApplicationService coachService, AuditService auditService,
			AthleteAccessInfoProvider accessInfo,
			AthleteTrainingPlanSummaryProvider trainingPlanSummaryProvider,
			AthleteDietSummaryProvider dietSummaryProvider,
			AthleteAssessmentSummaryProvider assessmentSummaryProvider) {
		return new AthleteApplicationService(repository, coachService, auditService, accessInfo,
				trainingPlanSummaryProvider, dietSummaryProvider, assessmentSummaryProvider);
	}

	@Bean
	public AthleteAccessService athleteAccessService(AthleteRepository repository) {
		return new AthleteAccessService(repository);
	}
}
