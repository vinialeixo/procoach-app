package com.fitness.procoach.coach.application;

import com.fitness.procoach.coach.domain.Coach;
import com.fitness.procoach.coach.domain.CoachId;
import com.fitness.procoach.coach.domain.CoachRepository;
import com.fitness.procoach.coach.domain.CoachStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Fachada pública do módulo coach (T-058). É o único ponto pelo qual os demais
 * módulos (athlete/assessment/nutrition/training) resolvem o Coach do usuário
 * autenticado — respeitando o boundary do Modulith: nunca acessam o domínio ou
 * a infraestrutura do coach diretamente.
 *
 * <p>Framework-agnostic: registrado como bean pela configuração da camada de
 * infraestrutura.</p>
 */
public class CoachApplicationService {

	private final CoachRepository repository;
	private final Consumer<UUID> onCoachRegistered;

	public CoachApplicationService(CoachRepository repository) {
		this(repository, userId -> {
		});
	}

	public CoachApplicationService(CoachRepository repository, Consumer<UUID> onCoachRegistered) {
		this.repository = repository;
		this.onCoachRegistered = onCoachRegistered == null ? userId -> {
		} : onCoachRegistered;
	}

	/**
	 * Resolve o Coach ACTIVE vinculado ao usuário autenticado (subject do JWT).
	 * Lança {@link CoachNotActiveException} se o usuário não tem Coach ou o
	 * Coach não está ACTIVE. É a âncora da T-058: o coachId nunca vem do
	 * request — é sempre derivado do usuário autenticado.
	 */
	public CoachId requireCoachIdByUserId(UUID userId) {
		Coach coach = repository.findByUserId(userId)
				.orElseThrow(() -> new CoachNotActiveException(userId));
		if (coach.status() != CoachStatus.ACTIVE) {
			throw new CoachNotActiveException(userId);
		}
		return coach.id();
	}

	/**
	 * O coach vinculado ao usuário pode autenticar? Usuário sem Coach (ou com
	 * Coach SUSPENDED/CANCELLED) não pode logar nem renovar token (T-102).
	 */
	public boolean isCoachAccessAllowed(UUID userId) {
		return repository.findByUserId(userId)
				.map(coach -> coach.status() == CoachStatus.ACTIVE)
				.orElse(false);
	}

	/**
	 * Resolve o UUID do Coach vinculado ao usuário (sem lançar exceção quando
	 * o usuário não é coach). Usado por {@code GET /api/v1/auth/me}.
	 */
	public Optional<UUID> findCoachIdByUserId(UUID userId) {
		return repository.findByUserId(userId).map(coach -> coach.id().value());
	}

	/**
	 * Resolve o agregado Coach ACTIVE vinculado ao usuário autenticado.
	 * Mesma semântica de {@link #requireCoachIdByUserId}, mas devolve o agregado
	 * para operações que precisam dos invariantes de domínio (ex.: carteira).
	 */
	public Coach requireActiveCoachByUserId(UUID userId) {
		Coach coach = repository.findByUserId(userId)
				.orElseThrow(() -> new CoachNotActiveException(userId));
		if (coach.status() != CoachStatus.ACTIVE) {
			throw new CoachNotActiveException(userId);
		}
		return coach;
	}

	/**
	 * Nome do coach para o preview do convite de onboarding (T-103). Devolve
	 * vazio se o coach não existir; o chamador decide como tratar.
	 */
	public Optional<String> findNameById(UUID coachId) {
		return repository.findById(CoachId.of(coachId)).map(Coach::name);
	}

	/**
	 * Cria o agregado Coach vinculado ao usuário autenticável (User.id) no
	 * momento do cadastro do coach (T-058). Idempotente: se o usuário já tem um
	 * Coach, devolve o existente sem duplicar.
	 */
	public CoachId registerCoach(UUID userId, String name) {
		if (repository.existsByUserId(userId)) {
			return repository.findByUserId(userId).orElseThrow().id();
		}
		Coach coach = Coach.register(CoachId.generate(), userId, name);
		CoachId savedId = repository.save(coach).id();
		onCoachRegistered.accept(userId);
		return savedId;
	}

	/**
	 * Lista administrativa de coaches (T-104/US-043), sem expor o agregado.
	 * Filtra por status e, por padrão, esconde arquivados ({@code CANCELLED}).
	 */
	public List<CoachSummary> list(CoachStatus status, boolean includeArchived) {
		return repository.findAll().stream()
				.filter(coach -> includeArchived || coach.status() != CoachStatus.CANCELLED)
				.filter(coach -> status == null || coach.status() == status)
				.map(CoachApplicationService::toSummary)
				.toList();
	}

	/**
	 * Resumo administrativo de um coach; 404 genérico quando não existe.
	 * A visibilidade de arquivados é decidida pela camada admin.
	 */
	public CoachSummary requireSummaryById(UUID coachId) {
		return toSummary(requireCoach(coachId));
	}

	/**
	 * Suspende um coach ACTIVE (T-105/US-043). Transição inválida lança
	 * {@link IllegalStateException}; a camada admin traduz para 409.
	 */
	public CoachSummary suspend(UUID coachId) {
		Coach coach = requireCoach(coachId);
		coach.suspend();
		return toSummary(repository.save(coach));
	}

	/**
	 * Reativa um coach SUSPENDED (T-105/US-043). Transição inválida lança
	 * {@link IllegalStateException}; a camada admin traduz para 409.
	 */
	public CoachSummary reactivate(UUID coachId) {
		Coach coach = requireCoach(coachId);
		coach.reactivate();
		return toSummary(repository.save(coach));
	}

	/**
	 * Arquiva (soft-delete) um coach ACTIVE/SUSPENDED (T-105/US-043). O bloqueio
	 * por atletas ativos é decidido pela camada admin antes de chamar este método.
	 */
	public CoachSummary cancel(UUID coachId) {
		Coach coach = requireCoach(coachId);
		coach.cancel();
		return toSummary(repository.save(coach));
	}

	private Coach requireCoach(UUID coachId) {
		return repository.findById(CoachId.of(coachId))
				.orElseThrow(() -> new CoachNotFoundException(coachId));
	}

	private static CoachSummary toSummary(Coach coach) {
		return new CoachSummary(coach.id().value(), coach.userId(), coach.name(), coach.status(),
				coach.createdAt(), coach.updatedAt());
	}

	/** Dados públicos do coach para leitura administrativa (nunca expõe JPA). */
	public record CoachSummary(UUID id, UUID userId, String name, CoachStatus status,
			Instant createdAt, Instant updatedAt) {
	}
}
