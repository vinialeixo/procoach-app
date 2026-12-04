package com.fitness.procoach.security.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Reset da senha de outro administrador.")
public record ResetAdminPasswordRequest(
		@Schema(description = "Nova senha (8 a 72 caracteres)") @NotBlank @Size(min = 8, max = 72) String newPassword) {
}
