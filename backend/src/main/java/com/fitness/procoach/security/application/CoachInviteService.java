package com.fitness.procoach.security.application;

import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.coach.application.CoachApplicationService;
import com.fitness.procoach.security.domain.CoachInvite;
import com.fitness.procoach.security.domain.CoachInviteRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Convite do coach (primeira credencial): o admin cria o coach com acesso
 * pendente (usuário desabilitado) e o coach define a própria senha por um link
 * de uso único. Mesmo padrão do {@link AthleteInviteService}: token só em hash,
 * TTL de 7 dias, revogação e aceite idempotente sob concorrência.
 */
@Service
public class CoachInviteService {

	/** Validade do convite. */
	public static final Duration TTL = Duration.ofDays(7);

	private static final SecureRandom RANDOM = new SecureRandom();

	private final CoachInviteRepository invites;
	private final UserRepository users;
	private final CoachApplicationService coachService;
	private final AuthService authService;
	private final AuditService auditService;
	private final CoachInviteMailer mailer;
	private final PasswordEncoder passwordEncoder;

	public CoachInviteService(CoachInviteRepository invites, UserRepository users,
			CoachApplicationService coachService, AuthService authService, AuditService auditService,
			CoachInviteMailer mailer, PasswordEncoder passwordEncoder) {
		this.invites = invites;
		this.users = users;
		this.coachService = coachService;
		this.authService = authService;
		this.auditService = auditService;
		this.mailer = mailer;
		this.passwordEncoder = passwordEncoder;
	}

	/** Convite criado; o token só existe aqui, nunca é recuperável depois. */
	public record CreatedInvite(UUID inviteId, UUID coachId, UUID userId, String email, String token,
			Instant expiresAt, boolean emailSent) {
	}

	/** O que o coach vê antes de definir a senha. */
	public record InvitePreview(String coachName, String email, Instant expiresAt) {
	}

	/** Resumo sem token (reenvio/revogação). */
	public record InviteSummary(UUID id, UUID coachId, UUID userId, String email, Instant expiresAt,
			Instant createdAt, String status) {
	}

	/**
	 * Emite um convite de uso único para o coach criado pelo admin. O usuário já
	 * deve existir desabilitado (T-105 cria User + Coach + invite na mesma
	 * transação); o e-mail do convite precisa ser o da credencial. Convites
	 * pendentes anteriores do mesmo coach são revogados.
	 */
	@Transactional
	public CreatedInvite issue(UUID actorUserId, UUID coachId, UUID userId, String email) {
		return issue(actorUserId, coachId, userId, email, "COACH_INVITED");
	}

	private CreatedInvite issue(UUID actorUserId, UUID coachId, UUID userId, String email, String auditEvent) {
		User user = users.findById(userId)
				.orElseThrow(() -> new IllegalStateException("Usuário do convite não existe: " + userId));
		String cleanEmail = email.trim();
		if (!user.getEmail().equalsIgnoreCase(cleanEmail)) {
			throw new IllegalArgumentException("E-mail do convite difere do e-mail da credencial");
		}
		if (user.isEnabled()) {
			throw new IllegalStateException("Coach já possui acesso ativo");
		}
		Instant now = Instant.now();
		revokeOpen(coachId, now);
		Instant expiresAt = now.plus(TTL);
		String token = newToken();
		CoachInvite invite = invites.save(
				CoachInvite.create(coachId, userId, cleanEmail, hash(token), now, expiresAt));
		auditService.record("CoachInvite", invite.getId(), auditEvent, actorUserId,
				AuditData.of("coachId", coachId, "userId", userId, "email", cleanEmail, "expiresAt", expiresAt));
		boolean emailSent = deliver(invite, token);
		return new CreatedInvite(invite.getId(), coachId, userId, cleanEmail, token, expiresAt, emailSent);
	}

	/**
	 * Reenvia o convite do coach: revoga o pendente anterior e emite um novo link
	 * de uso único (7 dias) para o mesmo e-mail. Sem convite anterior ou com o
	 * coach já ativo, lança {@link IllegalStateException} (409 no controller).
	 */
	@Transactional
	public CreatedInvite resend(UUID actorUserId, UUID coachId) {
		CoachInvite previous = invites.findAllByCoachId(coachId).stream()
				.max(Comparator.comparing(CoachInvite::getCreatedAt))
				.orElseThrow(() -> new IllegalStateException("Não há convite anterior para reenviar"));
		if (users.findById(previous.getUserId()).map(User::isEnabled).orElse(false)) {
			throw new IllegalStateException("Coach já possui acesso ativo");
		}
		return issue(actorUserId, coachId, previous.getUserId(), previous.getEmail(), "COACH_INVITE_RESENT");
	}

	/**
	 * Revoga os convites em aberto do coach e audita {@code COACH_INVITE_REVOKED}
	 * para cada um. Sem convite pendente, lança {@link IllegalStateException}.
	 */
	@Transactional
	public List<InviteSummary> revoke(UUID actorUserId, UUID coachId) {
		Instant now = Instant.now();
		List<CoachInvite> open = invites.findOpenByCoachId(coachId);
		if (open.isEmpty()) {
			throw new IllegalStateException("Não há convite pendente para revogar");
		}
		return revokeAndAudit(actorUserId, coachId, open, now);
	}

	/**
	 * Revoga silenciosamente os convites em aberto do coach (se existirem) e
	 * audita cada revogação. Usado ao suspender ou arquivar um coach.
	 */
	@Transactional
	public void revokeOpenIfAny(UUID actorUserId, UUID coachId) {
		List<CoachInvite> open = invites.findOpenByCoachId(coachId);
		if (open.isEmpty()) {
			return;
		}
		revokeAndAudit(actorUserId, coachId, open, Instant.now());
	}

	private List<InviteSummary> revokeAndAudit(UUID actorUserId, UUID coachId, List<CoachInvite> open, Instant now) {
		return open.stream().map(invite -> {
			invite.revoke(now);
			CoachInvite saved = invites.save(invite);
			auditService.record("CoachInvite", saved.getId(), "COACH_INVITE_REVOKED", actorUserId,
					AuditData.of("coachId", coachId, "email", saved.getEmail()));
			return summary(saved, now);
		}).toList();
	}

	/** Dados do convite para a tela de aceite; 404 genérico se não for utilizável. */
	@Transactional(readOnly = true)
	public InvitePreview preview(String token) {
		CoachInvite invite = invites.findByTokenHash(hash(token))
				.filter(i -> i.isUsable(Instant.now()))
				.orElseThrow(InvalidInviteException::new);
		if (!coachService.isCoachAccessAllowed(invite.getUserId())) {
			throw new InvalidInviteException();
		}
		String name = coachService.findNameById(invite.getCoachId()).orElseThrow(InvalidInviteException::new);
		return new InvitePreview(name, invite.getEmail(), invite.getExpiresAt());
	}

	/**
	 * Aceita o convite: grava o hash da senha escolhida no usuário previamente
	 * desabilitado, habilita o login, consome o convite e devolve a sessão já
	 * autenticada. A linha do convite fica travada durante o aceite, então dois
	 * aceites simultâneos do mesmo link não criam duas credenciais nem habilitam
	 * o coach duas vezes.
	 */
	@Transactional
	public AuthTokens accept(String token, String password) {
		requirePassword(password);
		PasswordPolicy.validateBcryptLimit(password);
		Instant now = Instant.now();
		CoachInvite invite = invites.findByTokenHashForUpdate(hash(token))
				.filter(i -> i.isUsable(now))
				.orElseThrow(InvalidInviteException::new);
		if (!coachService.isCoachAccessAllowed(invite.getUserId())) {
			throw new InvalidInviteException();
		}
		User user = users.findById(invite.getUserId()).orElseThrow(InvalidInviteException::new);
		if (user.isEnabled()) {
			throw new InvalidInviteException();
		}
		user.changePassword(passwordEncoder.encode(password));
		user.enable();
		users.save(user);
		invite.markUsed(now);
		invites.save(invite);
		auditService.record("CoachInvite", invite.getId(), "COACH_INVITE_ACCEPTED", user.getId(),
				AuditData.of("coachId", invite.getCoachId(), "email", invite.getEmail()));
		return authService.issueSession(user);
	}

	/** Status do convite para a listagem administrativa — sem expor token. */
	public static String statusOf(CoachInvite invite, Instant now) {
		if (invite.getUsedAt() != null) {
			return "ACCEPTED";
		}
		if (invite.getRevokedAt() != null) {
			return "REVOKED";
		}
		if (!now.isBefore(invite.getExpiresAt())) {
			return "EXPIRED";
		}
		return "PENDING";
	}

	private InviteSummary summary(CoachInvite invite, Instant now) {
		return new InviteSummary(invite.getId(), invite.getCoachId(), invite.getUserId(), invite.getEmail(),
				invite.getExpiresAt(), invite.getCreatedAt(), statusOf(invite, now));
	}

	private void revokeOpen(UUID coachId, Instant now) {
		for (CoachInvite previous : invites.findOpenByCoachId(coachId)) {
			previous.revoke(now);
			invites.save(previous);
		}
	}

	private boolean deliver(CoachInvite invite, String token) {
		if (!mailer.available()) {
			return false;
		}
		String coachName = coachService.findNameById(invite.getCoachId()).orElse("");
		return mailer.send(new CoachInviteMailer.InviteEmail(invite.getCoachId(), coachName, invite.getEmail(),
				token, invite.getExpiresAt()));
	}

	private static void requirePassword(String password) {
		if (password == null || password.isBlank() || password.length() < 8 || password.length() > 72) {
			throw new IllegalArgumentException("Senha deve ter entre 8 e 72 caracteres");
		}
	}

	private static String newToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	static String hash(String token) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 indisponível", e);
		}
	}
}
