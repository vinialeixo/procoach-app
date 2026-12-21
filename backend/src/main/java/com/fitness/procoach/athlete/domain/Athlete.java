package com.fitness.procoach.athlete.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate root do bounded context athlete (T-048).
 *
 * <p>O {@code id} é único e imutável (US-002): gerado automaticamente pelo
 * sistema e nunca alterado ou reutilizado após a criação. Referências a outros
 * agregados (coach) são sempre por UUID, nunca por objeto aninhado.</p>
 *
 * <p>O domínio é framework-agnostic: nenhuma anotação Spring/JPA aqui.</p>
 */
public final class Athlete {

	private static final BigDecimal MIN_HEIGHT_CM = new BigDecimal("50");
	private static final BigDecimal MAX_HEIGHT_CM = new BigDecimal("300");
	private static final LocalDate MIN_BIRTH_DATE = LocalDate.of(1900, 1, 1);

	private final AthleteId id;
	private final UUID coachId;
	private Name name;
	private Sex sex;
	private LocalDate birthDate;
	private Height height;
	private Weight weight;
	private Goal goal;
	/** E-mail informado no cadastro (opcional; usado para pré-preencher o convite — T-096). */
	private String email;
	private AthleteStatus status;
	private final Instant createdAt;
	private Instant updatedAt;
	private boolean deleted;
	private Instant deletedAt;

	/** Diff de um campo alterado em {@link #updateProfile}. */
	public record FieldChange(String before, String after) {
	}

	private Athlete(AthleteId id, UUID coachId, Name name, Sex sex, LocalDate birthDate,
			Height height, Weight weight, Goal goal, String email, AthleteStatus status,
			Instant createdAt, Instant updatedAt, boolean deleted, Instant deletedAt) {
		this.id = Objects.requireNonNull(id, "id must not be null");
		this.coachId = Objects.requireNonNull(coachId, "coachId must not be null");
		this.name = Objects.requireNonNull(name, "name must not be null");
		this.sex = Objects.requireNonNull(sex, "sex must not be null");
		this.birthDate = Objects.requireNonNull(birthDate, "birthDate must not be null");
		if (birthDate.isAfter(LocalDate.now())) {
			throw new IllegalArgumentException("birthDate must not be in the future");
		}
		this.height = Objects.requireNonNull(height, "height must not be null");
		this.weight = Objects.requireNonNull(weight, "weight must not be null");
		this.goal = Objects.requireNonNull(goal, "goal must not be null");
		this.email = normalizeEmail(email);
		this.status = Objects.requireNonNull(status, "status must not be null");
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
		this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
		this.deleted = deleted;
		this.deletedAt = deletedAt;
	}

	/**
	 * Cria um novo atleta (US-001). O ID é gerado pelo chamador via
	 * {@link AthleteId#generate()}; o status inicial é {@code ACTIVE}.
	 */
	public static Athlete register(AthleteId id, UUID coachId, Name name, Sex sex, LocalDate birthDate,
			Height height, Weight weight, Goal goal, String email) {
		Instant now = Instant.now();
		return new Athlete(id, coachId, name, sex, birthDate, height, weight, goal, email,
				AthleteStatus.ACTIVE, now, now, false, null);
	}

	/**
	 * Reconstrói um atleta a partir do estado persistido (uso do adapter de
	 * infraestrutura). Não gera novos timestamps nem altera o status.
	 */
	public static Athlete reconstitute(AthleteId id, UUID coachId, Name name, Sex sex, LocalDate birthDate,
			Height height, Weight weight, Goal goal, String email, AthleteStatus status,
			Instant createdAt, Instant updatedAt, boolean deleted, Instant deletedAt) {
		return new Athlete(id, coachId, name, sex, birthDate, height, weight, goal, email,
				status, createdAt, updatedAt, deleted, deletedAt);
	}

	/** E-mail opcional normalizado; vazio vira {@code null} para não persistir string em branco. */
	private static String normalizeEmail(String email) {
		if (email == null || email.isBlank()) {
			return null;
		}
		return email.trim();
	}

	/**
	 * Exclusão lógica do atleta (US-002/UML 4.1.2): o registro nunca é removido
	 * fisicamente — é apenas marcado como excluído, preservando o histórico.
	 */
	public void softDelete() {
		if (this.deleted) {
			throw new IllegalStateException("Athlete has been soft-deleted: " + this.id);
		}
		this.deleted = true;
		this.deletedAt = Instant.now();
		this.updatedAt = Instant.now();
	}

	/**
	 * Atualiza parcialmente os dados cadastrais do atleta (Issue #151).
	 * Valida faixa de altura (50–300 cm) e data de nascimento (1900-01-01 até hoje).
	 * Retorna o mapa de campos efetivamente alterados (before -> after) para auditoria.
	 */
	public Map<String, FieldChange> updateProfile(Name newName, Sex newSex, LocalDate newBirthDate,
			Height newHeight, Weight newWeight, Goal newGoal, String newEmail) {
		if (this.deleted) {
			throw new IllegalStateException("Athlete has been soft-deleted: " + this.id);
		}
		if (newBirthDate != null) {
			if (newBirthDate.isAfter(LocalDate.now())) {
				throw new IllegalArgumentException("birthDate must not be in the future");
			}
			if (newBirthDate.isBefore(MIN_BIRTH_DATE)) {
				throw new IllegalArgumentException("birthDate must not be before 1900-01-01");
			}
		}
		if (newHeight != null) {
			if (newHeight.value().compareTo(MIN_HEIGHT_CM) < 0 || newHeight.value().compareTo(MAX_HEIGHT_CM) > 0) {
				throw new IllegalArgumentException("height must be between 50 and 300 cm");
			}
		}

		Map<String, FieldChange> changes = new LinkedHashMap<>();
		if (newName != null && !newName.equals(this.name)) {
			changes.put("name", new FieldChange(this.name.value(), newName.value()));
			this.name = newName;
		}
		if (newSex != null && newSex != this.sex) {
			changes.put("sex", new FieldChange(this.sex.name(), newSex.name()));
			this.sex = newSex;
		}
		if (newBirthDate != null && !newBirthDate.equals(this.birthDate)) {
			changes.put("birthDate", new FieldChange(this.birthDate.toString(), newBirthDate.toString()));
			this.birthDate = newBirthDate;
		}
		if (newHeight != null && !newHeight.equals(this.height)) {
			changes.put("height", new FieldChange(this.height.toString(), newHeight.toString()));
			this.height = newHeight;
		}
		if (newWeight != null && !newWeight.equals(this.weight)) {
			changes.put("weight", new FieldChange(this.weight.toString(), newWeight.toString()));
			this.weight = newWeight;
		}
		if (newGoal != null && newGoal != this.goal) {
			changes.put("goal", new FieldChange(this.goal.name(), newGoal.name()));
			this.goal = newGoal;
		}
		String normalizedEmail = normalizeEmail(newEmail);
		if (normalizedEmail != null && !Objects.equals(normalizedEmail, this.email)) {
			changes.put("email", new FieldChange(this.email, normalizedEmail));
			this.email = normalizedEmail;
		}

		if (!changes.isEmpty()) {
			this.updatedAt = Instant.now();
		}
		return changes;
	}

	/**
	 * Troca o estado do acompanhamento (US-005). Atleta removido não muda de
	 * estado, e trocar para o estado atual é recusado.
	 */
	public void changeStatus(AthleteStatus newStatus) {
		Objects.requireNonNull(newStatus, "newStatus must not be null");
		if (this.deleted) {
			throw new IllegalStateException("Athlete has been soft-deleted: " + this.id);
		}
		if (this.status == newStatus) {
			throw new IllegalStateException("Athlete is already " + newStatus);
		}
		this.status = newStatus;
		this.updatedAt = Instant.now();
	}

	public AthleteId id() {
		return id;
	}

	public UUID coachId() {
		return coachId;
	}

	public Name name() {
		return name;
	}

	public Sex sex() {
		return sex;
	}

	public LocalDate birthDate() {
		return birthDate;
	}

	public Height height() {
		return height;
	}

	public Weight weight() {
		return weight;
	}

	public Goal goal() {
		return goal;
	}

	/** E-mail opcional informado no cadastro; {@code null} quando não informado. */
	public String email() {
		return email;
	}

	public AthleteStatus status() {
		return status;
	}

	public Instant createdAt() {
		return createdAt;
	}

	public Instant updatedAt() {
		return updatedAt;
	}

	public boolean isDeleted() {
		return deleted;
	}

	public Instant deletedAt() {
		return deletedAt;
	}
}
