package com.fitness.procoach.training.infrastructure.persistence;

import java.math.BigDecimal;
import java.util.UUID;

import com.fitness.procoach.training.domain.model.ActivityBlockType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "training_activity_block")
public class ActivityBlockJpaEntity {

	@Id
	private UUID id;

	@Column(name = "training_id", nullable = false)
	private UUID trainingId;

	@Enumerated(EnumType.STRING)
	@Column(name = "block_type", nullable = false, length = 20)
	private ActivityBlockType blockType;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String description;

	@Column(name = "duration_seconds", nullable = false)
	private int durationSeconds;

	@Column(nullable = false, precision = 5, scale = 2)
	private BigDecimal met;

	@Column(name = "order_index", nullable = false)
	private int orderIndex;

	protected ActivityBlockJpaEntity() {
	}

	public UUID getId() {
		return this.id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public UUID getTrainingId() {
		return this.trainingId;
	}

	public void setTrainingId(UUID trainingId) {
		this.trainingId = trainingId;
	}

	public ActivityBlockType getBlockType() {
		return this.blockType;
	}

	public void setBlockType(ActivityBlockType blockType) {
		this.blockType = blockType;
	}

	public String getDescription() {
		return this.description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public int getDurationSeconds() {
		return this.durationSeconds;
	}

	public void setDurationSeconds(int durationSeconds) {
		this.durationSeconds = durationSeconds;
	}

	public BigDecimal getMet() {
		return this.met;
	}

	public void setMet(BigDecimal met) {
		this.met = met;
	}

	public int getOrderIndex() {
		return this.orderIndex;
	}

	public void setOrderIndex(int orderIndex) {
		this.orderIndex = orderIndex;
	}

}
