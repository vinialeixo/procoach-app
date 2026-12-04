package com.fitness.procoach.admin.interfaces;

import com.fitness.procoach.coach.domain.CoachStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Transição administrativa do coach (T-105/US-043). {@code ACTIVE} reativa;
 * {@code SUSPENDED} suspende; {@code CANCELLED} arquiva (soft-delete).
 */
public record ChangeCoachStatusRequest(
		@NotNull(message = "Status é obrigatório") CoachStatus status,
		@Size(max = 500, message = "Motivo deve ter no máximo 500 caracteres") String reason) {
}
