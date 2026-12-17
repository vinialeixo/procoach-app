package com.fitness.procoach.assessment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Agregado raiz do bounded context Assessment (Avaliação Física).
 *
 * <p>Regras de domínio aplicadas:
 * <ul>
 *   <li>A data da avaliação é obrigatória (US-007).</li>
 *   <li>O agregado é imutável: cada nova avaliação cria um novo registro, nunca
 *       sobrescreve o anterior (US-008 / regra inegociável 3).</li>
 *   <li>Referências a outros agregados são sempre por UUID (coachId, athleteId).</li>
 *   <li>Domínio framework-agnostic: nenhuma anotação Spring/JPA.</li>
 * </ul>
 */
public final class Assessment {

	private final AssessmentId id;
	private final UUID athleteId;
	private final UUID coachId;
	private final LocalDate assessmentDate;
	private final BodyMeasurements measurements;
	private final BmrEquation bmrEquation;
	private final BigDecimal activityFactor;
	private final Instant createdAt;
	private final Instant updatedAt;
	private final long version;

	private Assessment(AssessmentId id, UUID athleteId, UUID coachId, LocalDate assessmentDate,
			BodyMeasurements measurements, BmrEquation bmrEquation, BigDecimal activityFactor,
			Instant createdAt, Instant updatedAt, long version) {
		this.id = Objects.requireNonNull(id, "id must not be null");
		this.athleteId = Objects.requireNonNull(athleteId, "athleteId must not be null");
		this.coachId = Objects.requireNonNull(coachId, "coachId must not be null");
		this.assessmentDate = Objects.requireNonNull(assessmentDate, "assessmentDate must not be null");
		this.measurements = Objects.requireNonNull(measurements, "measurements must not be null");
		this.bmrEquation = bmrEquation != null ? bmrEquation : BmrEquation.DEFAULT;
		this.activityFactor = activityFactor != null ? activityFactor : AssessmentMetricsCalculator.DEFAULT_ACTIVITY_FACTOR;
		if (this.activityFactor.compareTo(BigDecimal.ONE) < 0) {
			throw new IllegalArgumentException("activityFactor deve ser >= 1.0, recebido: " + this.activityFactor);
		}
		if (this.bmrEquation == BmrEquation.KATCH_MCARDLE && this.measurements.bodyFatPercentage() == null) {
			throw new IllegalArgumentException("Katch-McArdle requer bodyFatPercentage informado na avaliação");
		}
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
		this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
		this.version = version;
	}

	/**
	 * Cria uma nova avaliação usando a equação padrão de TMB e fator de atividade padrão.
	 */
	public static Assessment create(UUID athleteId, UUID coachId, LocalDate assessmentDate,
			BodyMeasurements measurements) {
		return create(athleteId, coachId, assessmentDate, measurements,
				BmrEquation.DEFAULT, AssessmentMetricsCalculator.DEFAULT_ACTIVITY_FACTOR);
	}

	/**
	 * Cria uma nova avaliação com equação de TMB e fator de atividade (NEAT) configuráveis (T-116).
	 */
	public static Assessment create(UUID athleteId, UUID coachId, LocalDate assessmentDate,
			BodyMeasurements measurements, BmrEquation bmrEquation, BigDecimal activityFactor) {
		Objects.requireNonNull(assessmentDate, "assessmentDate must not be null");
		Instant now = Instant.now();
		return new Assessment(AssessmentId.generate(), athleteId, coachId, assessmentDate, measurements,
				bmrEquation, activityFactor, now, now, 1L);
	}

	/**
	 * Reconstitui o agregado a partir do estado persistido (uso exclusivo da
	 * camada de infraestrutura).
	 */
	public static Assessment reconstitute(AssessmentId id, UUID athleteId, UUID coachId,
			LocalDate assessmentDate, BodyMeasurements measurements, Instant createdAt,
			Instant updatedAt, long version) {
		return reconstitute(id, athleteId, coachId, assessmentDate, measurements,
				BmrEquation.DEFAULT, AssessmentMetricsCalculator.DEFAULT_ACTIVITY_FACTOR,
				createdAt, updatedAt, version);
	}

	/**
	 * Reconstitui o agregado a partir do estado persistido com equação de TMB e fator de atividade (T-116).
	 */
	public static Assessment reconstitute(AssessmentId id, UUID athleteId, UUID coachId,
			LocalDate assessmentDate, BodyMeasurements measurements, BmrEquation bmrEquation,
			BigDecimal activityFactor, Instant createdAt, Instant updatedAt, long version) {
		return new Assessment(id, athleteId, coachId, assessmentDate, measurements,
				bmrEquation, activityFactor, createdAt, updatedAt, version);
	}

	public AssessmentId id() {
		return id;
	}

	public UUID athleteId() {
		return athleteId;
	}

	public UUID coachId() {
		return coachId;
	}

	public LocalDate assessmentDate() {
		return assessmentDate;
	}

	public BodyMeasurements measurements() {
		return measurements;
	}

	public BmrEquation bmrEquation() {
		return bmrEquation;
	}

	public BigDecimal activityFactor() {
		return activityFactor;
	}

	public Instant createdAt() {
		return createdAt;
	}

	public Instant updatedAt() {
		return updatedAt;
	}

	public long version() {
		return version;
	}
}
