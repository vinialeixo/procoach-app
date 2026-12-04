package com.fitness.procoach.coach.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Porta de persistência do agregado Coach. A implementação vive na camada de
 * infraestrutura.
 */
public interface CoachRepository {

	Coach save(Coach coach);

	Optional<Coach> findById(CoachId id);

	/** Resolve o Coach vinculado ao usuário autenticável (User.id — subject do JWT). */
	Optional<Coach> findByUserId(UUID userId);

	boolean existsByUserId(UUID userId);

	/** Todos os coaches, ordenados por nome (leitura administrativa — T-104). */
	List<Coach> findAll();
}
