package com.fitness.procoach.security.interfaces;

import java.util.UUID;

import com.fitness.procoach.security.application.AuthService;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Perfil atual do usuário autenticado (GET /api/v1/auth/me).")
public record CurrentUserResponse(
		UUID userId,
		String username,
		String email,
		String role,
		UUID coachId,
		UUID athleteId,
		boolean active,
		boolean mustChangePassword) {

	public static CurrentUserResponse from(AuthService.CurrentUserProfile profile) {
		return new CurrentUserResponse(
				profile.userId(),
				profile.username(),
				profile.email(),
				profile.role(),
				profile.coachId(),
				profile.athleteId(),
				profile.active(),
				profile.mustChangePassword());
	}
}
