package com.fitness.procoach.assessment.infrastructure;

import com.fitness.procoach.assessment.application.AssessmentApplicationService;
import com.fitness.procoach.assessment.domain.Assessment;
import com.fitness.procoach.athlete.application.AthleteApplicationService.ProtocolSummary.AssessmentSummary;
import com.fitness.procoach.athlete.application.AthleteAssessmentSummaryProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Adaptador SPI do módulo {@code assessment} para o resumo de protocolos do
 * atleta (Issue #147).
 */
@Component
public class AssessmentProtocolSummaryAdapter implements AthleteAssessmentSummaryProvider {

	private final AssessmentApplicationService assessmentApplicationService;

	public AssessmentProtocolSummaryAdapter(AssessmentApplicationService assessmentApplicationService) {
		this.assessmentApplicationService = assessmentApplicationService;
	}

	@Override
	public List<AssessmentSummary> findAssessmentSummariesByAthlete(UUID athleteId) {
		List<Assessment> assessments = assessmentApplicationService.history(athleteId);
		List<AssessmentSummary> summaries = new ArrayList<>(assessments.size());
		int lastIndex = assessments.size() - 1;
		for (int i = 0; i < assessments.size(); i++) {
			Assessment assessment = assessments.get(i);
			summaries.add(new AssessmentSummary(
					assessment.id().value(),
					assessment.assessmentDate().toString(),
					i == lastIndex));
		}
		return summaries;
	}
}
