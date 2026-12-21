package com.fitness.procoach.security.application;

import java.util.Optional;
import java.util.UUID;

/**
 * Consulta o e-mail de acesso (habilitado) de um atleta sem expor entidades internas de security.
 */
public interface AthleteEmailQuery {

	Optional<String> emailOf(UUID athleteId);
}
