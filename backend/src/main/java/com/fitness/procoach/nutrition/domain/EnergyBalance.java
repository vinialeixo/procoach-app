package com.fitness.procoach.nutrition.domain;

import java.math.BigDecimal;

/**
 * Balanço energético de uma dieta em relação ao gasto energético total (GET/GCDT)
 * do atleta (T-030/US-07, evoluído em T-117/#259 com o Modelo Completo da decisão #251).
 * Negativo = déficit, positivo = superávit.
 *
 * @param getKcal         gasto energético total usado no cálculo (TMB + NEAT + TEF + treino, kcal/dia)
 * @param balanceKcal     calorias da dieta menos o GET (kcal/dia)
 * @param balancePercent  balanço em % do GET, 2 casas
 * @param classification  déficit, manutenção ou superávit
 * @param tmbKcal         taxa metabólica basal (kcal/dia), ou null no modo legado
 * @param neatKcal        parcela de atividade não-exercício (TMB × fator NEAT − TMB, kcal/dia), ou null no modo legado
 * @param tefKcal         efeito térmico dos alimentos (kcal/dia; 0 por padrão), ou null no modo legado
 * @param trainingKcal    gasto médio diário líquido de treino via METs (kcal/dia), ou null no modo legado
 */
public record EnergyBalance(BigDecimal getKcal, BigDecimal balanceKcal, BigDecimal balancePercent,
		Classification classification, BigDecimal tmbKcal, BigDecimal neatKcal, BigDecimal tefKcal,
		BigDecimal trainingKcal) {

	public EnergyBalance(BigDecimal getKcal, BigDecimal balanceKcal, BigDecimal balancePercent,
			Classification classification) {
		this(getKcal, balanceKcal, balancePercent, classification, null, null, null, null);
	}

	public enum Classification {
		DEFICIT,
		MAINTENANCE,
		SURPLUS
	}
}
