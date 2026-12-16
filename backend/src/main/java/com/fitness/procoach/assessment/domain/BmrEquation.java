package com.fitness.procoach.assessment.domain;

/**
 * Equações suportadas para cálculo da Taxa Metabólica Basal (TMB) na avaliação
 * física (T-116 / #258).
 *
 * <p>Padrão definido em decisão de produto (#250): {@link #HARRIS_BENEDICT}.</p>
 */
public enum BmrEquation {

	/** Equação de Harris-Benedict revisada (Roza &amp; Shizgal, 1984). */
	HARRIS_BENEDICT,

	/** Equação de Mifflin-St Jeor (1990). */
	MIFFLIN_ST_JEOR,

	/** Equação de Katch-McArdle (baseada em massa magra; requer percentual de gordura). */
	KATCH_MCARDLE;

	/** Equação padrão quando não informada no registro da avaliação (#250). */
	public static final BmrEquation DEFAULT = HARRIS_BENEDICT;
}
