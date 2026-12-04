package com.fitness.procoach.security.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência do convite do coach. */
public interface CoachInviteRepository {

	CoachInvite save(CoachInvite invite);

	/** Busca pelo hash do token travando a linha (aceite concorrente do mesmo convite). */
	Optional<CoachInvite> findByTokenHashForUpdate(String tokenHash);

	Optional<CoachInvite> findByTokenHash(String tokenHash);

	/** Convites ainda não usados nem revogados do coach (podem estar expirados). */
	List<CoachInvite> findOpenByCoachId(UUID coachId);

	/** Todos os convites do coach (reenvio/revogação). */
	List<CoachInvite> findAllByCoachId(UUID coachId);
}
