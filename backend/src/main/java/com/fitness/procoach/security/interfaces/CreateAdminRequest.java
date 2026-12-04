package com.fitness.procoach.security.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Dados para criar um novo administrador.")
public record CreateAdminRequest(
		@Schema(description = "Username de login") @NotBlank @Size(max = 100) String username,
		@Schema(description = "E-mail do administrador") @NotBlank @Size(max = 180) String email,
		@Schema(description = "Senha inicial (8 a 72 caracteres)") @NotBlank @Size(min = 8, max = 72) String password) {
}
