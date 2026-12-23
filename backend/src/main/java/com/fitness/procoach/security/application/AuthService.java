package com.fitness.procoach.security.application;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.fitness.procoach.athlete.application.AthleteAccessService;
import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.coach.application.CoachApplicationService;
import com.fitness.procoach.security.domain.Permission;
import com.fitness.procoach.security.domain.RefreshToken;
import com.fitness.procoach.security.domain.RefreshTokenRepository;
import com.fitness.procoach.security.domain.Role;
import com.fitness.procoach.security.domain.RoleRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;

/**
 * Fachada de autenticação do ProCoach (T-008): login em duas etapas
 * (senha -> TOTP quando o MFA está ativo), emissão/renovação de JWT e
 * ativação do MFA. Todo o acesso a domínio passa pelas portas
 * {@link UserRepository}/{@link RoleRepository}.
 */
@Service
public class AuthService {

	public static final String ADMIN_ROLE = "ADMIN";
	public static final String COACH_ROLE = "COACH";
	public static final String ATHLETE_ROLE = "ATHLETE";

	private static final String TOTP_ISSUER = "ProCoach";
	private static final UUID UNKNOWN_USER_AGGREGATE_ID = new UUID(0L, 0L);

	/**
	 * Máximo de tentativas para gravações na conta do usuário que perderam uma
	 * corrida de concorrência (guarda de versão do {@code @Version} do JPA).
	 */
	private static final int OPTIMISTIC_LOCK_MAX_ATTEMPTS = 3;

	private final UserRepository userRepository;
	private final RoleRepository roleRepository;
	private final RoleService roleService;
	private final RefreshTokenRepository refreshTokenRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtTokenService tokenService;
	private final TotpService totpService;
	private final CoachApplicationService coachService;
	private final AthleteAccessService athleteAccessService;
	private final LoginAttemptTracker loginAttemptTracker;
	private final TransactionTemplate transactionTemplate;
	private final TransactionTemplate requiresNewTransactionTemplate;

	/**
	 * MFA/TOTP desligado por padrão (ver backlog T-059). Com a flag desligada o
	 * login não exige o segundo fator, mesmo que a conta tenha o MFA ativado.
	 */
	private final boolean mfaEnabled;

	private final AuditService auditService;

	public AuthService(UserRepository userRepository, RoleRepository roleRepository,
			RoleService roleService, RefreshTokenRepository refreshTokenRepository, PasswordEncoder passwordEncoder,
			JwtTokenService tokenService, TotpService totpService, CoachApplicationService coachService,
			AthleteAccessService athleteAccessService, LoginAttemptTracker loginAttemptTracker,
			PlatformTransactionManager transactionManager,
			@Value("${procoach.security.mfa.enabled:false}") boolean mfaEnabled,
			AuditService auditService) {
		this.auditService = auditService;
		this.mfaEnabled = mfaEnabled;
		this.userRepository = userRepository;
		this.roleRepository = roleRepository;
		this.roleService = roleService;
		this.refreshTokenRepository = refreshTokenRepository;
		this.passwordEncoder = passwordEncoder;
		this.tokenService = tokenService;
		this.totpService = totpService;
		this.coachService = coachService;
		this.athleteAccessService = athleteAccessService;
		this.loginAttemptTracker = loginAttemptTracker;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
		this.requiresNewTransactionTemplate = new TransactionTemplate(transactionManager);
		this.requiresNewTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	/** Resultado do login: ou o usuário já está autenticado, ou falta o segundo fator. */
	public record LoginResult(boolean mfaRequired, String challengeId, AuthTokens tokens) {

		static LoginResult mfaRequired(String challengeId) {
			return new LoginResult(true, challengeId, null);
		}

		static LoginResult authenticated(AuthTokens tokens) {
			return new LoginResult(false, null, tokens);
		}
	}

	/** Resultado do cadastro de coach: usuário criado + sessão já autenticada. */
	public record CoachRegistration(UUID userId, AuthTokens tokens) {
	}

	/** Perfil do usuário autenticado retornado por {@code GET /api/v1/auth/me}. */
	public record CurrentUserProfile(UUID userId, String username, String email, String role, UUID coachId,
			UUID athleteId, boolean active, boolean mustChangePassword) {
	}

	/**
	 * Cadastro programático de coach (o endpoint público {@code /register} foi
	 * removido em T-102: coaches entram apenas por convite do admin, eliminando
	 * enumeração pública de e-mails). Valida o limite de 72 bytes UTF-8 do BCrypt.
	 */
	@Transactional
	public CoachRegistration registerCoach(String name, String email, String rawPassword) {
		PasswordPolicy.validateBcryptLimit(rawPassword);
		if (userRepository.findByEmail(email).isPresent()) {
			throw new EmailAlreadyRegisteredException(email);
		}
		Role coach = findOrCreateRole(COACH_ROLE, Set.of(Permission.MANAGE_ATHLETES, Permission.MANAGE_PROTOCOLS));
		User user = User.create(email, email, passwordEncoder.encode(rawPassword), Set.of(coach.getId()));
		User saved = userRepository.save(user);
		// T-058: o cadastro do coach também cria o agregado Coach vinculado ao
		// User.id (subject do JWT) — âncora da resolução server-side do coachId.
		coachService.registerCoach(saved.getId(), name);
		auditService.record("User", saved.getId(), null, "COACH_REGISTERED", saved.getId(), AuditData.of());
		return new CoachRegistration(saved.getId(), issueTokens(user));
	}

	/**
	 * Emite a credencial de um atleta, vinculada ao seu agregado (referência por
	 * UUID). O vínculo vira o claim {@code athleteId} do JWT, âncora do
	 * isolamento de dados da T-010.
	 */
	@Transactional
	public CoachRegistration registerAthleteCredential(String email, String rawPassword, UUID athleteId) {
		PasswordPolicy.validateBcryptLimit(rawPassword);
		if (userRepository.findByEmail(email).isPresent()) {
			throw new EmailAlreadyRegisteredException(email);
		}
		Role athlete = findOrCreateRole(ATHLETE_ROLE, Set.of(Permission.VIEW_OWN_DATA));
		User user = User.create(email, email, passwordEncoder.encode(rawPassword), Set.of(athlete.getId()));
		user.linkAthlete(athleteId);
		User saved = userRepository.save(user);
		auditService.record("User", saved.getId(), athleteId, "ATHLETE_CREDENTIAL_CREATED", saved.getId(),
				AuditData.of());
		return new CoachRegistration(saved.getId(), issueTokens(user));
	}

	/**
	 * Etapa 1 do login. O identificador aceita e-mail (qualquer papel) ou
	 * username (ex.: {@code admin}), conforme US-043. Aplica lockout progressivo
	 * após falhas consecutivas e registra {@code USER_LOGIN_FAILED} no
	 * {@code AuditLog} (sem nunca logar a senha).
	 */
	@Transactional
	public LoginResult login(String login, String rawPassword) {
		loginAttemptTracker.checkNotLocked(login);
		Optional<User> candidate = findByLogin(login);
		if (candidate.isEmpty() || !candidate.get().isEnabled()) {
			recordLoginFailure(candidate.orElse(null), login,
					candidate.isEmpty() ? "USER_NOT_FOUND" : "USER_DISABLED");
			throw new InvalidCredentialsException();
		}
		User user = candidate.get();
		if (rawPassword == null
				|| rawPassword.getBytes(StandardCharsets.UTF_8).length > PasswordPolicy.BCRYPT_MAX_UTF8_BYTES
				|| !passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
			recordLoginFailure(user, login, "INVALID_PASSWORD");
			throw new InvalidCredentialsException();
		}
		if (user.getAthleteId() != null && !athleteAccessService.isAccessAllowed(user.getAthleteId())) {
			recordLoginFailure(user, login, "ATHLETE_ACCESS_REVOKED");
			throw new InvalidCredentialsException();
		}
		if (isCoach(user) && !coachService.isCoachAccessAllowed(user.getId())) {
			recordLoginFailure(user, login, "COACH_ACCESS_REVOKED");
			throw new InvalidCredentialsException();
		}
		loginAttemptTracker.recordSuccess(login);
		if (mfaEnabled && user.isMfaEnabled()) {
			return LoginResult.mfaRequired(tokenService.issueMfaChallenge(user));
		}
		recordLogin(user);
		return LoginResult.authenticated(issueTokens(user));
	}

	/** Segunda etapa do login: valida o desafio de MFA e o código TOTP. */
	@Transactional
	public AuthTokens verifyMfaLogin(String challengeId, String code) {
		Jwt challenge = tokenService.parse(challengeId);
		tokenService.requireType(challenge, JwtTokenService.TYPE_MFA_CHALLENGE);
		User user = loadEnabledUser(challenge.getSubject());
		if (isCoach(user) && !coachService.isCoachAccessAllowed(user.getId())) {
			throw new InvalidCredentialsException();
		}
		if (!user.isMfaEnabled() || !totpService.verify(user.getMfaSecret(), code)) {
			throw new InvalidMfaCodeException();
		}
		recordLogin(user);
		return issueTokens(user);
	}

	/**
	 * Primeiro passo da ativação do MFA (usuário autenticado): gera o segredo TOTP.
	 * Cada tentativa roda em uma transação própria com o usuário recarregado do
	 * banco; se uma requisição concorrente gravar a mesma conta entre a leitura e o
	 * commit, a guarda de versão do {@code @Version} falha e a tentativa é repetida
	 * com estado fresco (no máximo {@value #OPTIMISTIC_LOCK_MAX_ATTEMPTS} vezes).
	 */
	public MfaSetupResult startMfaSetup(UUID userId) {
		return withOptimisticLockRetry(status -> doStartMfaSetup(userId));
	}

	private MfaSetupResult doStartMfaSetup(UUID userId) {
		User user = loadEnabledUser(userId.toString());
		if (user.isMfaEnabled()) {
			throw new MfaSetupException("MFA já está ativo para este usuário");
		}
		String secret = totpService.generateSecret();
		user.startMfaSetup(secret);
		userRepository.save(user);
		return new MfaSetupResult(secret, totpService.otpauthUrl(TOTP_ISSUER, user.getEmail(), secret));
	}

	/** Confirma a ativação do MFA com o primeiro código gerado pelo autenticador. */
	public void confirmMfaSetup(UUID userId, String code) {
		withOptimisticLockRetry(status -> {
			doConfirmMfaSetup(userId, code);
			return null;
		});
	}

	private void doConfirmMfaSetup(UUID userId, String code) {
		User user = loadEnabledUser(userId.toString());
		if (user.isMfaEnabled()) {
			throw new MfaSetupException("MFA já está ativo para este usuário");
		}
		if (user.getMfaSecret() == null || !totpService.verify(user.getMfaSecret(), code)) {
			throw new InvalidMfaCodeException();
		}
		user.confirmMfaSetup();
		userRepository.save(user);
	}

	/**
	 * Renova a sessão com rotação obrigatória de refresh token (issue #145).
	 * Cada refresh token tem {@code jti} único e pertence a uma família ({@code fid}).
	 * Se um token já utilizado for reapresentado, toda a família é revogada em
	 * transação independente e o evento {@code REFRESH_TOKEN_REUSE_DETECTED} é auditado.
	 */
	@Transactional
	public AuthTokens refresh(String refreshToken) {
		Jwt jwt = tokenService.parse(refreshToken);
		tokenService.requireType(jwt, JwtTokenService.TYPE_REFRESH);
		UUID jti = parseUuidClaim(jwt.getId(), "Refresh token sem jti válido");
		UUID familyId = parseUuidClaim(jwt.getClaimAsString(JwtTokenService.CLAIM_FAMILY_ID),
				"Refresh token sem família válida");
		RefreshToken stored = refreshTokenRepository.findByJti(jti)
				.orElseThrow(() -> new InvalidTokenException("Refresh token desconhecido ou revogado"));
		if (stored.isRevoked()) {
			throw new InvalidTokenException("Refresh token revogado");
		}
		if (stored.isUsed()) {
			revokeFamilyIndependently(familyId, stored.getUserId());
			throw new InvalidTokenException("Reuso de refresh token detectado; sessão revogada");
		}
		User user = loadEnabledUser(jwt.getSubject());
		requireTokenIssuedAfterPasswordChange(jwt, user);
		if (user.getAthleteId() != null && !athleteAccessService.isAccessAllowed(user.getAthleteId())) {
			throw new InvalidTokenException("Acesso do atleta revogado");
		}
		if (isCoach(user) && !coachService.isCoachAccessAllowed(user.getId())) {
			throw new InvalidTokenException("Acesso do coach revogado");
		}
		stored.markUsed(Instant.now());
		refreshTokenRepository.save(stored);
		return issueTokensInFamily(user, familyId);
	}

	/**
	 * Encerra a sessão invalidando toda a família do refresh token informado
	 * (issue #145). Operação idempotente para tokens já revogados.
	 */
	@Transactional
	public void logout(String refreshToken) {
		Jwt jwt = tokenService.parse(refreshToken);
		tokenService.requireType(jwt, JwtTokenService.TYPE_REFRESH);
		UUID jti = parseUuidClaim(jwt.getId(), "Refresh token sem jti válido");
		UUID familyId = parseUuidClaim(jwt.getClaimAsString(JwtTokenService.CLAIM_FAMILY_ID),
				"Refresh token sem família válida");
		Instant now = Instant.now();
		refreshTokenRepository.revokeFamily(familyId, now);
		UUID userId = parseUuidClaim(jwt.getSubject(), "Refresh token sem subject válido");
		userRepository.findById(userId).ifPresent(user -> auditService.record("User", user.getId(),
				user.getAthleteId(), "USER_LOGGED_OUT", user.getId(),
				AuditData.of("jti", jti.toString(), "familyId", familyId.toString())));
	}

	/**
	 * Retorna o perfil atual do usuário autenticado ({@code GET /api/v1/auth/me}):
	 * papel principal, {@code coachId}/{@code athleteId} e status ativo.
	 */
	@Transactional(readOnly = true)
	public CurrentUserProfile me(UUID userId) {
		User user = loadEnabledUser(userId.toString());
		String role = primaryRole(user);
		UUID coachId = COACH_ROLE.equals(role) ? coachService.findCoachIdByUserId(userId).orElse(null) : null;
		UUID athleteId = user.getAthleteId();
		boolean active = user.isEnabled()
				&& (athleteId == null || athleteAccessService.isAccessAllowed(athleteId))
				&& (!COACH_ROLE.equals(role) || coachService.isCoachAccessAllowed(userId));
		return new CurrentUserProfile(user.getId(), user.getUsername(), user.getEmail(), role, coachId, athleteId,
				active, user.isMustChangePassword());
	}

	private void revokeFamilyIndependently(UUID familyId, UUID userId) {
		requiresNewTransactionTemplate.executeWithoutResult(status -> refreshTokenRepository.revokeFamily(familyId,
				Instant.now()));
		auditService.recordIndependent("User", userId, null, "REFRESH_TOKEN_REUSE_DETECTED", userId,
				AuditData.of("familyId", familyId.toString()));
	}

	private void recordLoginFailure(User user, String login, String reason) {
		loginAttemptTracker.recordFailure(login);
		String normalizedLogin = login == null ? "" : login.trim().toLowerCase(Locale.ROOT);
		UUID aggregateId = user != null ? user.getId() : UNKNOWN_USER_AGGREGATE_ID;
		UUID athleteId = user != null ? user.getAthleteId() : null;
		UUID actorId = user != null ? user.getId() : null;
		auditService.recordIndependent("User", aggregateId, athleteId, "USER_LOGIN_FAILED", actorId,
				AuditData.of("login", normalizedLogin, "reason", reason));
	}

	private static UUID parseUuidClaim(String value, String errorMessage) {
		if (value == null || value.isBlank()) {
			throw new InvalidTokenException(errorMessage);
		}
		try {
			return UUID.fromString(value);
		} catch (IllegalArgumentException ex) {
			throw new InvalidTokenException(errorMessage);
		}
	}

	/**
	 * Invalida refresh tokens emitidos antes da última troca/reset de senha
	 * (T-106/US-043). O claim {@code iat} tem precisão de segundos; comparamos a
	 * âncora truncada para não invalidar o token recém-emitido na mesma troca.
	 */
	private static void requireTokenIssuedAfterPasswordChange(Jwt jwt, User user) {
		Instant changedAt = user.getPasswordChangedAt();
		Instant issuedAt = jwt.getIssuedAt();
		if (changedAt != null && issuedAt != null
				&& issuedAt.isBefore(changedAt.truncatedTo(ChronoUnit.SECONDS))) {
			throw new InvalidTokenException("Senha alterada; faça login novamente");
		}
	}

	/** Login concluído (senha e, se ativo, segundo fator). O atleta aparece no histórico dele. */
	private void recordLogin(User user) {
		auditService.record("User", user.getId(), user.getAthleteId(), "USER_LOGGED_IN", user.getId(),
				AuditData.of("role", primaryRole(user)));
	}

	/** Emite a sessão de um usuário já validado (ex.: aceite de convite do coach). */
	AuthTokens issueSession(User user) {
		return issueTokens(user);
	}

	private AuthTokens issueTokens(User user) {
		return issueTokensInFamily(user, UUID.randomUUID());
	}

	private AuthTokens issueTokensInFamily(User user, UUID familyId) {
		String role = primaryRole(user);
		UUID jti = UUID.randomUUID();
		Instant now = Instant.now();
		refreshTokenRepository.save(RefreshToken.issue(jti, familyId, user.getId(), now,
				now.plus(tokenService.refreshTokenTtl())));
		return new AuthTokens(tokenService.issueAccessToken(user, role),
				tokenService.issueRefreshToken(user, jti, familyId),
				"Bearer", tokenService.accessTokenExpiresInSeconds(), role, user.getAthleteId(),
				user.isMustChangePassword());
	}

	/**
	 * Papel principal do usuário: ADMIN tem precedência sobre COACH, que tem
	 * precedência sobre ATHLETE (US-043). Só papéis ativos contam.
	 */
	private String primaryRole(User user) {
		Set<String> names = roleNames(user);
		if (names.contains(ADMIN_ROLE)) {
			return ADMIN_ROLE;
		}
		if (names.contains(COACH_ROLE)) {
			return COACH_ROLE;
		}
		if (names.contains(ATHLETE_ROLE)) {
			return ATHLETE_ROLE;
		}
		return names.stream().findFirst().orElseThrow(InvalidCredentialsException::new);
	}

	private Set<String> roleNames(User user) {
		Set<String> names = new java.util.TreeSet<>();
		for (UUID roleId : user.getRoleIds()) {
			roleRepository.findById(roleId).filter(Role::isActive).ifPresent(role -> names.add(role.getName()));
		}
		return names;
	}

	private boolean isCoach(User user) {
		return roleNames(user).contains(COACH_ROLE);
	}

	private Optional<User> findByLogin(String login) {
		if (login == null || login.isBlank()) {
			return Optional.empty();
		}
		String identifier = login.trim();
		Optional<User> byEmail = userRepository.findByEmail(identifier);
		return byEmail.isPresent() ? byEmail : userRepository.findByUsername(identifier);
	}

	private User loadEnabledUser(String subject) {
		User user = userRepository.findById(UUID.fromString(subject))
				.orElseThrow(() -> new InvalidTokenException("Usuário do token não existe"));
		if (!user.isEnabled()) {
			throw new InvalidTokenException("Usuário desabilitado");
		}
		return user;
	}

	/**
	 * Executa uma tentativa transacional de gravação na conta e a repete caso outra
	 * transação tenha commitado concorrentemente (a guarda de versão do
	 * {@code @Version} do JPA falhou com 0 linhas afetadas). A repetição é segura
	 * porque cada tentativa recarrega o agregado do banco e reaplica a mutação de
	 * domínio sobre o estado mais novo. Exceções de negócio propagam imediatamente
	 * (a transação da tentativa é revertida); só o conflito de versão é retentado.
	 */
	private <T> T withOptimisticLockRetry(TransactionCallback<T> attempt) {
		for (int attemptNumber = 1;; attemptNumber++) {
			try {
				return transactionTemplate.execute(attempt);
			} catch (ObjectOptimisticLockingFailureException ex) {
				if (attemptNumber >= OPTIMISTIC_LOCK_MAX_ATTEMPTS) {
					throw ex;
				}
			}
		}
	}

	private Role findOrCreateRole(String name, Set<Permission> permissions) {
		return roleService.findOrCreateRole(name, permissions);
	}
}
