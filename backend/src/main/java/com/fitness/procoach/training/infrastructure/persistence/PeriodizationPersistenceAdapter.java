package com.fitness.procoach.training.infrastructure.persistence;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import com.fitness.procoach.training.domain.model.Microcycle;
import com.fitness.procoach.training.domain.model.Periodization;
import com.fitness.procoach.training.domain.model.SplitMuscleGroup;
import com.fitness.procoach.training.domain.model.WeeklySplit;
import com.fitness.procoach.training.domain.repository.PeriodizationRepository;

import org.springframework.stereotype.Component;

@Component
public class PeriodizationPersistenceAdapter implements PeriodizationRepository {

	private final PeriodizationSpringDataRepository springDataRepository;

	public PeriodizationPersistenceAdapter(PeriodizationSpringDataRepository springDataRepository) {
		this.springDataRepository = springDataRepository;
	}

	@Override
	public Periodization save(Periodization periodization) {
		PeriodizationJpaEntity entity = this.springDataRepository.findById(periodization.getId())
			.orElseGet(PeriodizationJpaEntity::new);
		if (entity.getId() != null) {
			entity.getMicrocycles().clear();
			entity.getWeeklySplits().clear();
			this.springDataRepository.saveAndFlush(entity);
		}
		populateEntity(entity, periodization);
		PeriodizationJpaEntity saved = this.springDataRepository.save(entity);
		return toDomain(saved);
	}

	@Override
	public Optional<Periodization> findById(UUID id) {
		return this.springDataRepository.findById(id).map(this::toDomain);
	}

	@Override
	public List<Periodization> findByAthleteId(UUID athleteId) {
		return this.springDataRepository.findByAthleteId(athleteId).stream().map(this::toDomain).toList();
	}

	@Override
	public List<Periodization> findByCoachId(UUID coachId) {
		return this.springDataRepository.findByCoachId(coachId).stream().map(this::toDomain).toList();
	}

	@Override
	public List<Periodization> findByAthleteIdAndDeletedFalse(UUID athleteId) {
		return this.springDataRepository.findByAthleteIdAndDeletedFalse(athleteId).stream().map(this::toDomain).toList();
	}

	private void populateEntity(PeriodizationJpaEntity entity, Periodization domain) {
		entity.setId(domain.getId());
		entity.setAthleteId(domain.getAthleteId());
		entity.setCoachId(domain.getCoachId());
		entity.setName(domain.getName());
		entity.setDescription(domain.getDescription());
		entity.setStartDate(domain.getStartDate());
		entity.setEndDate(domain.getEndDate());
		entity.setStatus(domain.getStatus());
		entity.setCreatedAt(domain.getCreatedAt());
		entity.setUpdatedAt(domain.getUpdatedAt());
		entity.setDeleted(domain.isDeleted());
		entity.setDeletedAt(domain.getDeletedAt());

		entity.getMicrocycles().clear();
		for (Microcycle m : domain.getMicrocycles()) {
			MicrocycleJpaEntity me = new MicrocycleJpaEntity();
			me.setId(UUID.randomUUID());
			me.setPeriodizationId(domain.getId());
			me.setWeekNumber(m.weekNumber());
			me.setMicrocycleType(m.type());
			me.setNotes(m.notes());
			entity.getMicrocycles().add(me);
		}

		entity.getWeeklySplits().clear();
		for (WeeklySplit ws : domain.getWeeklySplits()) {
			WeeklySplitJpaEntity wse = new WeeklySplitJpaEntity();
			wse.setId(UUID.randomUUID());
			wse.setPeriodizationId(domain.getId());
			wse.setDayOfWeek(ws.dayOfWeek());
			wse.setLabel(ws.label());
			wse.setMuscleGroups(ws.muscleGroups().stream().map(Enum::name).collect(Collectors.joining(",")));
			wse.setRestDay(ws.restDay());
			entity.getWeeklySplits().add(wse);
		}
	}

	private Periodization toDomain(PeriodizationJpaEntity entity) {
		List<Microcycle> microcycles = entity.getMicrocycles()
			.stream()
			.map(me -> new Microcycle(me.getWeekNumber(), me.getMicrocycleType(), me.getNotes()))
			.toList();
		List<WeeklySplit> weeklySplits = entity.getWeeklySplits()
			.stream()
			.map(wse -> new WeeklySplit(wse.getDayOfWeek(), wse.getLabel(), parseMuscleGroups(wse.getMuscleGroups()),
					wse.isRestDay()))
			.toList();
		return new Periodization(entity.getId(), entity.getAthleteId(), entity.getCoachId(), entity.getName(),
				entity.getDescription(), entity.getStartDate(), entity.getEndDate(), entity.getStatus(), microcycles,
				weeklySplits, entity.getCreatedAt(), entity.getUpdatedAt(), entity.isDeleted(), entity.getDeletedAt());
	}

	private static List<SplitMuscleGroup> parseMuscleGroups(String raw) {
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		return Arrays.stream(raw.split(","))
			.map(String::trim)
			.filter(s -> !s.isEmpty())
			.map(SplitMuscleGroup::valueOf)
			.toList();
	}

}
