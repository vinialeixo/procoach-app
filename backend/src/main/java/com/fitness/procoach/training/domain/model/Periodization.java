package com.fitness.procoach.training.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public class Periodization {

	private final UUID id;

	private final UUID athleteId;

	private final UUID coachId;

	private String name;

	private String description;

	private final LocalDate startDate;

	private final LocalDate endDate;

	private PeriodizationStatus status;

	private final List<Microcycle> microcycles;

	private final List<WeeklySplit> weeklySplits;

	private final Instant createdAt;

	private Instant updatedAt;

	private boolean deleted;

	private Instant deletedAt;

	public Periodization(UUID id, UUID athleteId, UUID coachId, String name, String description, LocalDate startDate,
			LocalDate endDate, PeriodizationStatus status, Instant createdAt, Instant updatedAt, boolean deleted,
			Instant deletedAt) {
		this(id, athleteId, coachId, name, description, startDate, endDate, status, List.of(), List.of(), createdAt,
				updatedAt, deleted, deletedAt);
	}

	public Periodization(UUID id, UUID athleteId, UUID coachId, String name, String description, LocalDate startDate,
			LocalDate endDate, PeriodizationStatus status, List<Microcycle> microcycles, List<WeeklySplit> weeklySplits,
			Instant createdAt, Instant updatedAt, boolean deleted, Instant deletedAt) {
		this.id = Objects.requireNonNull(id, "id must not be null");
		this.athleteId = Objects.requireNonNull(athleteId, "athleteId must not be null");
		this.coachId = Objects.requireNonNull(coachId, "coachId must not be null");
		this.name = requireText(name, "name");
		this.description = description;
		this.startDate = Objects.requireNonNull(startDate, "startDate must not be null");
		this.endDate = Objects.requireNonNull(endDate, "endDate must not be null");
		if (endDate.isBefore(startDate)) {
			throw new IllegalArgumentException("endDate must not be before startDate");
		}
		this.status = Objects.requireNonNull(status, "status must not be null");
		this.microcycles = new ArrayList<>();
		if (microcycles != null) {
			validateAndCopyMicrocycles(microcycles, this.microcycles);
		}
		this.weeklySplits = new ArrayList<>();
		if (weeklySplits != null) {
			validateAndCopyWeeklySplits(weeklySplits, this.weeklySplits);
		}
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
		this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
		this.deleted = deleted;
		this.deletedAt = deletedAt;
	}

	public static Periodization create(UUID athleteId, UUID coachId, String name, String description,
			LocalDate startDate, LocalDate endDate) {
		Instant now = Instant.now();
		return new Periodization(UUID.randomUUID(), athleteId, coachId, name, description, startDate, endDate,
				PeriodizationStatus.DRAFT, now, now, false, null);
	}

	private static String requireText(String value, String field) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(field + " must not be blank");
		}
		return value;
	}

	public void updateDetails(String name, String description) {
		ensureNotDeleted();
		this.name = requireText(name, "name");
		this.description = description;
		touch();
	}

	/**
	 * Define ou substitui o esquema semanal de microciclos (T-119).
	 */
	public void updateMicrocycles(List<Microcycle> newMicrocycles) {
		ensureNotDeleted();
		List<Microcycle> validated = new ArrayList<>();
		if (newMicrocycles != null) {
			validateAndCopyMicrocycles(newMicrocycles, validated);
		}
		this.microcycles.clear();
		this.microcycles.addAll(validated);
		touch();
	}

	/**
	 * Define ou substitui a divisao muscular semanal (T-119).
	 */
	public void updateWeeklySplits(List<WeeklySplit> newWeeklySplits) {
		ensureNotDeleted();
		List<WeeklySplit> validated = new ArrayList<>();
		if (newWeeklySplits != null) {
			validateAndCopyWeeklySplits(newWeeklySplits, validated);
		}
		this.weeklySplits.clear();
		this.weeklySplits.addAll(validated);
		touch();
	}

	/**
	 * Total de semanas cobertas entre {@code startDate} e {@code endDate} (minimo 1).
	 */
	public int totalWeeks() {
		long days = ChronoUnit.DAYS.between(this.startDate, this.endDate);
		return Math.max(1, (int) (days / 7) + 1);
	}

	private static void validateAndCopyMicrocycles(List<Microcycle> source, List<Microcycle> target) {
		Set<Integer> seenWeeks = new HashSet<>();
		for (Microcycle m : source) {
			Objects.requireNonNull(m, "microcycle must not be null");
			if (!seenWeeks.add(m.weekNumber())) {
				throw new IllegalArgumentException("Duplicate microcycle weekNumber: " + m.weekNumber());
			}
			target.add(m);
		}
		target.sort(Comparator.comparingInt(Microcycle::weekNumber));
	}

	private static void validateAndCopyWeeklySplits(List<WeeklySplit> source, List<WeeklySplit> target) {
		Set<Integer> seenDays = new HashSet<>();
		for (WeeklySplit ws : source) {
			Objects.requireNonNull(ws, "weeklySplit must not be null");
			if (!seenDays.add(ws.dayOfWeek())) {
				throw new IllegalArgumentException("Duplicate weeklySplit dayOfWeek: " + ws.dayOfWeek());
			}
			target.add(ws);
		}
		target.sort(Comparator.comparingInt(WeeklySplit::dayOfWeek));
	}

	public void activate() {
		ensureNotDeleted();
		if (this.status != PeriodizationStatus.DRAFT) {
			throw new IllegalStateException("Only DRAFT periodizations can be activated, current: " + this.status);
		}
		this.status = PeriodizationStatus.ACTIVE;
		touch();
	}

	public void finish() {
		ensureNotDeleted();
		if (this.status != PeriodizationStatus.ACTIVE) {
			throw new IllegalStateException("Only ACTIVE periodizations can be finished, current: " + this.status);
		}
		this.status = PeriodizationStatus.FINISHED;
		touch();
	}

	public void archive() {
		ensureNotDeleted();
		if (this.status == PeriodizationStatus.ARCHIVED) {
			throw new IllegalStateException("Periodization is already archived");
		}
		this.status = PeriodizationStatus.ARCHIVED;
		touch();
	}

	public void softDelete() {
		ensureNotDeleted();
		this.deleted = true;
		this.deletedAt = Instant.now();
		touch();
	}

	private void ensureNotDeleted() {
		if (this.deleted) {
			throw new IllegalStateException("Periodization has been soft-deleted: " + this.id);
		}
	}

	private void touch() {
		this.updatedAt = Instant.now();
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getAthleteId() {
		return this.athleteId;
	}

	public UUID getCoachId() {
		return this.coachId;
	}

	public String getName() {
		return this.name;
	}

	public String getDescription() {
		return this.description;
	}

	public LocalDate getStartDate() {
		return this.startDate;
	}

	public LocalDate getEndDate() {
		return this.endDate;
	}

	public PeriodizationStatus getStatus() {
		return this.status;
	}

	public List<Microcycle> getMicrocycles() {
		return Collections.unmodifiableList(this.microcycles);
	}

	public List<WeeklySplit> getWeeklySplits() {
		return Collections.unmodifiableList(this.weeklySplits);
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

	public boolean isDeleted() {
		return this.deleted;
	}

	public Instant getDeletedAt() {
		return this.deletedAt;
	}

}
