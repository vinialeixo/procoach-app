package com.fitness.procoach.coach.application;

import java.util.UUID;

/**
 * Coach inexistente (ou não visível administrativamente) — T-104/US-043.
 * O módulo admin traduz para {@code 404 COACH_NOT_FOUND}.
 */
public class CoachNotFoundException extends RuntimeException {

	public static final String CODE = "COACH_NOT_FOUND";

	private final UUID coachId;

	public CoachNotFoundException(UUID coachId) {
		super("Coach não encontrado: " + coachId);
		this.coachId = coachId;
	}

	public UUID coachId() {
		return coachId;
	}
}
