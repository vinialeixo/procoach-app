package com.fitness.procoach.security.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Troca da própria senha; exige a senha atual.")
public record ChangeOwnPasswordRequest(
		@Schema(description = "Senha atual") @NotBlank String currentPassword,
		@Schema(description = "Nova senha (8 a 72 caracteres)") @NotBlank @Size(min = 8, max = 72) String newPassword) {
}
