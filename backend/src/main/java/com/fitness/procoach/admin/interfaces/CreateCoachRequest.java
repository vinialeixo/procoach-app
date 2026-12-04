package com.fitness.procoach.admin.interfaces;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Criação de coach por convite (T-105/US-043): apenas nome e e-mail. */
public record CreateCoachRequest(
		@NotBlank(message = "Nome é obrigatório") @Size(min = 2, max = 120, message = "Nome deve ter entre 2 e 120 caracteres") String name,
		@NotBlank(message = "E-mail é obrigatório") @Email(message = "E-mail inválido") @Size(max = 180) String email) {
}
