package com.fitness.procoach.admin.application;

/**
 * Estado de acesso do coach ao sistema (T-104/US-043), independente do ciclo
 * de vida do coach: um coach ACTIVE pode estar com convite pendente até aceitar
 * o convite e habilitar a credencial.
 */
public enum AdminAccessStatus {
	ACTIVE, INVITE_PENDING, DISABLED
}
