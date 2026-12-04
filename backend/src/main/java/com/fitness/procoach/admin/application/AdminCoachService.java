package com.fitness.procoach.admin.application;

import com.fitness.procoach.athlete.application.AthleteAccessInfoProvider;
import com.fitness.procoach.athlete.application.AthleteApplicationService;
import com.fitness.procoach.athlete.application.AthleteApplicationService.AthleteCounts;
import com.fitness.procoach.athlete.application.AthleteApplicationService.AthleteSummary;
import com.fitness.procoach.coach.application.CoachApplicationService;
import com.fitness.procoach.coach.application.CoachApplicationService.CoachSummary;
import com.fitness.procoach.coach.application.CoachNotFoundException;
import com.fitness.procoach.coach.domain.CoachStatus;
import com.fitness.procoach.security.application.UserService;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fachada de leitura do painel administrativo (T-104/US-043). Orquestra apenas
 * as APIs públicas de coach, athlete e security — nunca acessa domínio ou
 * infraestrutura de outro módulo. Leituras administrativas não geram auditoria
 * (US-043, BR-ADM-13).
 */
@org.springframework.stereotype.Service
@Transactional(readOnly = true)
public class AdminCoachService {

	private final CoachApplicationService coaches;
	private final AthleteApplicationService athletes;
	private final UserService users;
	private final AthleteAccessInfoProvider athleteAccess;

	public AdminCoachService(CoachApplicationService coaches, AthleteApplicationService athletes,
			UserService users, AthleteAccessInfoProvider athleteAccess) {
		this.coaches = coaches;
		this.athletes = athletes;
		this.users = users;
		this.athleteAccess = athleteAccess;
	}

	/** KPIs do painel: coaches por status, convites pendentes, atletas ativos e admins. */
	public AdminSummary summary() {
		List<CoachSummary> all = coaches.list(null, true);
		List<CoachSummary> visible = all.stream()
				.filter(coach -> coach.status() != CoachStatus.CANCELLED)
				.toList();
		Map<UUID, Boolean> enabled = users.enabledByUserIds(userIds(visible));
		Map<UUID, AthleteCounts> counts = athletes.countByCoachIds(coachIds(visible));

		long activeCoaches = visible.stream().filter(coach -> coach.status() == CoachStatus.ACTIVE).count();
		long suspendedCoaches = visible.stream().filter(coach -> coach.status() == CoachStatus.SUSPENDED).count();
		long cancelledCoaches = all.size() - visible.size();
		long pendingInvites = visible.stream()
				.filter(coach -> accessStatus(coach, enabled.get(coach.userId())) == AdminAccessStatus.INVITE_PENDING)
				.count();
		long activeAthletes = counts.values().stream().mapToLong(AthleteCounts::active).sum();

		return new AdminSummary(visible.size(), activeCoaches, suspendedCoaches, cancelledCoaches,
				pendingInvites, activeAthletes, users.countAdmins());
	}

	/** Lista de coaches com busca (nome/e-mail), filtros e contagem de atletas. */
	public AdminCoachList list(CoachStatus status, String accessStatus, String search, boolean includeArchived) {
		AdminAccessStatus accessFilter = parseAccessStatus(accessStatus);
		List<CoachSummary> coachesView = coaches.list(status, includeArchived);
		Map<UUID, String> emails = users.emailsByUserIds(userIds(coachesView));
		Map<UUID, Boolean> enabled = users.enabledByUserIds(userIds(coachesView));
		Map<UUID, AthleteCounts> counts = athletes.countByCoachIds(coachIds(coachesView));
		String term = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

		List<AdminCoachItem> items = coachesView.stream()
				.map(coach -> {
					String email = emails.get(coach.userId());
					return new AdminCoachItem(coach.id(), coach.name(), email, coach.status(),
							accessStatus(coach, enabled.get(coach.userId())),
							counts.getOrDefault(coach.id(), AthleteCounts.empty()).total(),
							counts.getOrDefault(coach.id(), AthleteCounts.empty()).active(),
							coach.createdAt(), null);
				})
				.filter(item -> term.isEmpty()
						|| item.name().toLowerCase(Locale.ROOT).contains(term)
						|| (item.email() != null && item.email().toLowerCase(Locale.ROOT).contains(term)))
				.filter(item -> accessFilter == null || item.accessStatus() == accessFilter)
				.toList();

		return new AdminCoachList(items, items.size());
	}

	/** Detalhe do coach com contagens por status de atleta. Arquivado não é visível. */
	public AdminCoachDetail detail(UUID coachId) {
		CoachSummary coach = requireVisibleCoach(coachId);
		String email = users.emailsByUserIds(List.of(coach.userId())).get(coach.userId());
		Boolean enabled = users.enabledByUserIds(List.of(coach.userId())).get(coach.userId());
		AthleteCounts counts = athletes.countByCoachIds(List.of(coachId))
				.getOrDefault(coachId, AthleteCounts.empty());

		return new AdminCoachDetail(coach.id(), coach.name(), email, coach.status(),
				accessStatus(coach, enabled), counts.total(), counts.active(), counts.paused(),
				counts.finished(), coach.createdAt(), null);
	}

	/** Atletas da carteira do coach — identidade, status, objetivo e acesso apenas. */
	public List<AdminAthleteItem> athletes(UUID coachId, String status) {
		requireVisibleCoach(coachId);
		return athletes.listByCoachId(coachId, status).stream()
				.map(athlete -> new AdminAthleteItem(athlete.id(), athlete.name(), athlete.status(),
						athlete.goal(), athleteAccessStatus(athlete), athlete.createdAt()))
				.toList();
	}

	private CoachSummary requireVisibleCoach(UUID coachId) {
		CoachSummary coach = coaches.requireSummaryById(coachId);
		if (coach.status() == CoachStatus.CANCELLED) {
			throw new CoachNotFoundException(coachId);
		}
		return coach;
	}

	private AdminAthleteAccessStatus athleteAccessStatus(AthleteSummary athlete) {
		if (athleteAccess.hasCredential(athlete.id())) {
			return AdminAthleteAccessStatus.HAS_ACCESS;
		}
		if (athleteAccess.pendingInvite(athlete.id()).isPresent()) {
			return AdminAthleteAccessStatus.INVITE_PENDING;
		}
		return AdminAthleteAccessStatus.NO_ACCESS;
	}

	private static AdminAccessStatus accessStatus(CoachSummary coach, Boolean enabled) {
		if (coach.status() != CoachStatus.ACTIVE) {
			return AdminAccessStatus.DISABLED;
		}
		return Boolean.TRUE.equals(enabled) ? AdminAccessStatus.ACTIVE : AdminAccessStatus.INVITE_PENDING;
	}

	private static AdminAccessStatus parseAccessStatus(String accessStatus) {
		if (accessStatus == null || accessStatus.isBlank()) {
			return null;
		}
		try {
			return AdminAccessStatus.valueOf(accessStatus.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			throw new IllegalArgumentException("Estado de acesso inválido: " + accessStatus);
		}
	}

	private static List<UUID> userIds(Collection<CoachSummary> coaches) {
		return coaches.stream().map(CoachSummary::userId).toList();
	}

	private static List<UUID> coachIds(Collection<CoachSummary> coaches) {
		return coaches.stream().map(CoachSummary::id).toList();
	}

	public record AdminSummary(long totalCoaches, long activeCoaches, long suspendedCoaches,
			long cancelledCoaches, long pendingInvites, long activeAthletes, long adminCount) {
	}

	public record AdminCoachList(List<AdminCoachItem> items, int total) {
	}

	public record AdminCoachItem(UUID coachId, String name, String email, CoachStatus status,
			AdminAccessStatus accessStatus, long athleteCount, long activeAthleteCount,
			Instant createdAt, Instant inviteExpiresAt) {
	}

	public record AdminCoachDetail(UUID coachId, String name, String email, CoachStatus status,
			AdminAccessStatus accessStatus, long athleteCount, long activeAthleteCount,
			long pausedAthleteCount, long finishedAthleteCount, Instant createdAt, Instant inviteExpiresAt) {
	}

	public record AdminAthleteItem(UUID athleteId, String name, String status, String goal,
			AdminAthleteAccessStatus accessStatus, Instant createdAt) {
	}
}
