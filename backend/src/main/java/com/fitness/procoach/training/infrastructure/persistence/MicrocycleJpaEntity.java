package com.fitness.procoach.training.infrastructure.persistence;

import java.util.UUID;

import com.fitness.procoach.training.domain.model.MicrocycleType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "training_microcycle")
public class MicrocycleJpaEntity {

	@Id
	private UUID id;

	@Column(name = "periodization_id", nullable = false)
	private UUID periodizationId;

	@Column(name = "week_number", nullable = false)
	private int weekNumber;

	@Enumerated(EnumType.STRING)
	@Column(name = "microcycle_type", nullable = false)
	private MicrocycleType microcycleType;

	@Column(columnDefinition = "TEXT")
	private String notes;

	protected MicrocycleJpaEntity() {
	}

	public UUID getId() {
		return this.id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public UUID getPeriodizationId() {
		return this.periodizationId;
	}

	public void setPeriodizationId(UUID periodizationId) {
		this.periodizationId = periodizationId;
	}

	public int getWeekNumber() {
		return this.weekNumber;
	}

	public void setWeekNumber(int weekNumber) {
		this.weekNumber = weekNumber;
	}

	public MicrocycleType getMicrocycleType() {
		return this.microcycleType;
	}

	public void setMicrocycleType(MicrocycleType microcycleType) {
		this.microcycleType = microcycleType;
	}

	public String getNotes() {
		return this.notes;
	}

	public void setNotes(String notes) {
		this.notes = notes;
	}

}
