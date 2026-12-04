package com.fitness.procoach.admin.application;

/**
 * Reenvio/revogação sem convite pendente ou com o coach já ativo (T-105/US-043).
 * A camada interfaces traduz para {@code 409 INVITE_NOT_PENDING}.
 */
public class CoachInviteNotPendingException extends RuntimeException {

	public static final String CODE = "INVITE_NOT_PENDING";

	public CoachInviteNotPendingException(String message, Throwable cause) {
		super(message, cause);
	}
}
