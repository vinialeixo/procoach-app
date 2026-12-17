package com.fitness.procoach.training.domain.model;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * Bloco não-resistido (cardio ou alongamento) vinculado a uma sessão de treino (T-120 / #262).
 * Alimenta automaticamente o cálculo semanal de gasto energético via METs (T-117).
 */
public class ActivityBlock {

	private final UUID id;

	private final ActivityBlockType type;

	private final String description;

	private final int durationSeconds;

	private final BigDecimal met;

	private final int orderIndex;

	public ActivityBlock(UUID id, ActivityBlockType type, String description, int durationSeconds, BigDecimal met,
			int orderIndex) {
		this.id = Objects.requireNonNull(id, "id must not be null");
		this.type = Objects.requireNonNull(type, "type must not be null");
		if (description == null || description.isBlank()) {
			throw new IllegalArgumentException("description must not be blank");
		}
		this.description = description.trim();
		if (durationSeconds <= 0) {
			throw new IllegalArgumentException("durationSeconds must be positive, got: " + durationSeconds);
		}
		this.durationSeconds = durationSeconds;
		BigDecimal resolvedMet = met != null ? met : type.defaultMet();
		if (resolvedMet.signum() <= 0) {
			throw new IllegalArgumentException("met must be greater than zero, got: " + resolvedMet);
		}
		this.met = resolvedMet;
		if (orderIndex < 0) {
			throw new IllegalArgumentException("orderIndex must not be negative, got: " + orderIndex);
		}
		this.orderIndex = orderIndex;
	}

	public static ActivityBlock create(ActivityBlockType type, String description, int durationSeconds,
			BigDecimal met, int orderIndex) {
		return new ActivityBlock(UUID.randomUUID(), type, description, durationSeconds, met, orderIndex);
	}

	/**
	 * Duração em minutos (arredondada, mínimo 1 min) para cálculo de METs em {@link ActivityEnergyExpenditure}.
	 */
	public int durationMinutesRounded() {
		return Math.max(1, (int) Math.round(this.durationSeconds / 60.0));
	}

	public UUID getId() {
		return this.id;
	}

	public ActivityBlockType getType() {
		return this.type;
	}

	public String getDescription() {
		return this.description;
	}

	public int getDurationSeconds() {
		return this.durationSeconds;
	}

	public BigDecimal getMet() {
		return this.met;
	}

	public int getOrderIndex() {
		return this.orderIndex;
	}

}
