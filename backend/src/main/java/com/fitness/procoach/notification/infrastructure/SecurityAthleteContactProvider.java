package com.fitness.procoach.notification.infrastructure;

import com.fitness.procoach.notification.application.AthleteContactProvider;
import com.fitness.procoach.security.application.AthleteEmailQuery;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Adaptador que consulta o e-mail do atleta na API pública do módulo {@code security}.
 */
@Component
class SecurityAthleteContactProvider implements AthleteContactProvider {

	private final AthleteEmailQuery athleteEmailQuery;

	SecurityAthleteContactProvider(AthleteEmailQuery athleteEmailQuery) {
		this.athleteEmailQuery = athleteEmailQuery;
	}

	@Override
	public Optional<String> emailOf(UUID athleteId) {
		return athleteEmailQuery.emailOf(athleteId);
	}
}
