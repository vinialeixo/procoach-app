package com.fitness.procoach.security.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Dados do convite exibidos ao coach antes de definir a senha.")
public record CoachInvitePreviewResponse(String coachName, String email, Instant expiresAt) {
}
