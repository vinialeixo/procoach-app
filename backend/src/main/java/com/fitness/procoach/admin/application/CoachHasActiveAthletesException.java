package com.fitness.procoach.admin.application;

import java.util.UUID;

/**
 * Arquivamento bloqueado porque o coach ainda tem atletas ativos (T-105/US-043).
 * A camada interfaces traduz para {@code 409 COACH_HAS_ACTIVE_ATHLETES}.
 */
public class CoachHasActiveAthletesException extends RuntimeException {

	public static final String CODE = "COACH_HAS_ACTIVE_ATHLETES";

	private final UUID coachId;
	private final long activeAthletes;

	public CoachHasActiveAthletesException(UUID coachId, long activeAthletes) {
		super("O coach possui " + activeAthletes + " atleta(s) ativo(s) e não pode ser arquivado");
		this.coachId = coachId;
		this.activeAthletes = activeAthletes;
	}

	public UUID coachId() {
		return coachId;
	}

	public long activeAthletes() {
		return activeAthletes;
	}
}
