package com.fitness.procoach.security.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Redefinição de senha com token de uso único.")
public record ResetPasswordRequest(
		@Schema(description = "Token de recuperação recebido por e-mail") @NotBlank String token,
		@Schema(description = "Nova senha (8 a 72 caracteres)") @NotBlank @Size(min = 8, max = 72) String newPassword) {
}
