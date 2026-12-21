package com.fitness.procoach.security.infrastructure;

import com.fitness.procoach.security.application.AthleteEmailQuery;
import com.fitness.procoach.security.domain.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Entrega o e-mail de acesso do atleta (o mesmo do convite) via porta pública {@link AthleteEmailQuery}.
 */
@Component
public class UserContactProvider implements AthleteEmailQuery {

	private final UserRepository users;

	public UserContactProvider(UserRepository users) {
		this.users = users;
	}

	@Override
	public Optional<String> emailOf(UUID athleteId) {
		return users.findByAthleteId(athleteId).filter(user -> user.isEnabled()).map(user -> user.getEmail());
	}
}
