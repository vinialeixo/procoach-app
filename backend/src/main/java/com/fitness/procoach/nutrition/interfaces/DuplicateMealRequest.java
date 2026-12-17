package com.fitness.procoach.nutrition.interfaces;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * DTO de entrada para duplicar uma refeição existente em uma dieta em rascunho (T-122 / #264).
 */
@Schema(description = "Dados opcionais para a cópia da refeição (nome, horário e ordem).")
public record DuplicateMealRequest(
        @Schema(description = "Novo nome da refeição duplicada (padrão: '<nome original> (cópia)')", example = "Jantar")
        @Size(max = 120, message = "name deve ter no máximo 120 caracteres") String name,
        @Schema(description = "Novo horário sugerido (HH:mm). Se omitido, mantém o horário da refeição original.", example = "20:00")
        @Size(max = 10, message = "time deve ter no máximo 10 caracteres") String time,
        @Schema(description = "Ordem da nova refeição no dia. Se omitido, entra ao final da lista.", example = "5")
        @PositiveOrZero(message = "order deve ser >= 0") Integer order) {
}
