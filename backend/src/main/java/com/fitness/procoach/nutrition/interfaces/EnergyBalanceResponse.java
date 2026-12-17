package com.fitness.procoach.nutrition.interfaces;

import com.fitness.procoach.nutrition.application.DietApplicationService;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Balanço energético de uma dieta (T-030/US-07): compara as calorias prescritas
 * com o gasto energético total (GET) da avaliação mais recente do atleta.
 */
@Schema(description = "Déficit/superávit calórico da dieta em relação ao GET integrado (TMB + NEAT + TEF + treino).")
public record EnergyBalanceResponse(
		@Schema(description = "Identificador da dieta") UUID dietId,
		@Schema(description = "Calorias diárias da dieta (kcal)", example = "1400.0") double calories,
		@Schema(description = "Taxa metabólica basal (kcal/dia)", example = "1335") BigDecimal tmbKcal,
		@Schema(description = "Parcela de atividade não-exercício / NEAT (kcal/dia)", example = "267") BigDecimal neatKcal,
		@Schema(description = "Efeito térmico dos alimentos / TEF (kcal/dia)", example = "0") BigDecimal tefKcal,
		@Schema(description = "Gasto médio diário líquido de treino via METs (kcal/dia)", example = "291") BigDecimal trainingKcal,
		@Schema(description = "Gasto energético total integrado (kcal/dia)", example = "1893") BigDecimal getKcal,
		@Schema(description = "Calorias da dieta menos o GET (kcal/dia); negativo = déficit",
				example = "-493") BigDecimal balanceKcal,
		@Schema(description = "Balanço em % do GET", example = "-26.04") BigDecimal balancePercent,
		@Schema(description = "DEFICIT, MAINTENANCE (±5% do GET) ou SURPLUS", example = "DEFICIT") String classification,
		@Schema(description = "Data da avaliação usada no cálculo", example = "2026-09-01") LocalDate basedOnAssessmentDate,
		@Schema(description = "Peso da avaliação usada no cálculo (kg)", example = "61.0") BigDecimal weightKg) {

	public static EnergyBalanceResponse from(DietApplicationService.DietEnergyBalance result) {
		return new EnergyBalanceResponse(result.diet().id().value(),
				result.diet().calculateTotalsFromMeals().calories(),
				result.profile().tmbKcal(), result.balance().neatKcal(), result.balance().tefKcal(),
				result.balance().trainingKcal(), result.balance().getKcal(), result.balance().balanceKcal(),
				result.balance().balancePercent(), result.balance().classification().name(),
				result.profile().assessmentDate(), result.profile().weightKg());
	}
}
