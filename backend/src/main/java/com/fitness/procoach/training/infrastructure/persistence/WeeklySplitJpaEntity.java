package com.fitness.procoach.training.infrastructure.persistence;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "training_weekly_split")
public class WeeklySplitJpaEntity {

	@Id
	private UUID id;

	@Column(name = "periodization_id", nullable = false)
	private UUID periodizationId;

	@Column(name = "day_of_week", nullable = false)
	private int dayOfWeek;

	@Column(length = 120)
	private String label;

	@Column(name = "muscle_groups", columnDefinition = "TEXT", nullable = false)
	private String muscleGroups = "";

	@Column(name = "rest_day", nullable = false)
	private boolean restDay;

	protected WeeklySplitJpaEntity() {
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

	public int getDayOfWeek() {
		return this.dayOfWeek;
	}

	public void setDayOfWeek(int dayOfWeek) {
		this.dayOfWeek = dayOfWeek;
	}

	public String getLabel() {
		return this.label;
	}

	public void setLabel(String label) {
		this.label = label;
	}

	public String getMuscleGroups() {
		return this.muscleGroups;
	}

	public void setMuscleGroups(String muscleGroups) {
		this.muscleGroups = muscleGroups != null ? muscleGroups : "";
	}

	public boolean isRestDay() {
		return this.restDay;
	}

	public void setRestDay(boolean restDay) {
		this.restDay = restDay;
	}

}
