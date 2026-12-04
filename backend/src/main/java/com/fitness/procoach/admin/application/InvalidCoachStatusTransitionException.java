package com.fitness.procoach.admin.application;

/**
 * Transição de status do coach não permitida pelo domínio (T-105/US-043).
 * A camada interfaces traduz para {@code 409 INVALID_COACH_STATUS_TRANSITION}.
 */
public class InvalidCoachStatusTransitionException extends RuntimeException {

	public static final String CODE = "INVALID_COACH_STATUS_TRANSITION";

	public InvalidCoachStatusTransitionException(String message) {
		super(message);
	}
}
