package com.fitness.procoach.security.application;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.fitness.procoach.athlete.application.AthleteAccessService;
import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.coach.application.CoachApplicationService;
import com.fitness.procoach.security.domain.Permission;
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

	/**
	 * Máximo de tentativas para gravações na conta do usuário que perderam uma
	 * corrida de concorrência (guarda de versão do {@code @Version} do JPA).
	 */
	private static final int OPTIMISTIC_LOCK_MAX_ATTEMPTS = 3;

	private final UserRepository userRepository;
	private final RoleRepository roleRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtTokenService tokenService;
	private final TotpService totpService;
	private final CoachApplicationService coachService;
	private final AthleteAccessService athleteAccessService;
	private final TransactionTemplate transactionTemplate;

	/**
	 * MFA/TOTP desligado por padrão (ver backlog T-059). Com a flag desligada o
	 * login não exige o segundo fator, mesmo que a conta tenha o MFA ativado.
	 */
	private final boolean mfaEnabled;

	private final AuditService auditService;

	public AuthService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder,
			JwtTokenService tokenService, TotpService totpService, CoachApplicationService coachService,
			AthleteAccessService athleteAccessService, PlatformTransactionManager transactionManager,
			@Value("${procoach.security.mfa.enabled:false}") boolean mfaEnabled,
			AuditService auditService) {
		this.auditService = auditService;
		this.mfaEnabled = mfaEnabled;
		this.userRepository = userRepository;
		this.roleRepository = roleRepository;
		this.passwordEncoder = passwordEncoder;
		this.tokenService = tokenService;
		this.totpService = totpService;
		this.coachService = coachService;
		this.athleteAccessService = athleteAccessService;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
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

	@Transactional
	public CoachRegistration registerCoach(String name, String email, String rawPassword) {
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
	 * username (ex.: {@code admin}), conforme US-043.
	 */
	@Transactional
	public LoginResult login(String login, String rawPassword) {
		User user = findByLogin(login)
				.filter(User::isEnabled)
				.orElseThrow(InvalidCredentialsException::new);
		if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
			throw new InvalidCredentialsException();
		}
		if (user.getAthleteId() != null && !athleteAccessService.isAccessAllowed(user.getAthleteId())) {
			throw new InvalidCredentialsException();
		}
		if (isCoach(user) && !coachService.isCoachAccessAllowed(user.getId())) {
			throw new InvalidCredentialsException();
		}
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

	@Transactional(readOnly = true)
	public AuthTokens refresh(String refreshToken) {
		Jwt jwt = tokenService.parse(refreshToken);
		tokenService.requireType(jwt, JwtTokenService.TYPE_REFRESH);
		User user = loadEnabledUser(jwt.getSubject());
		requireTokenIssuedAfterPasswordChange(jwt, user);
		if (user.getAthleteId() != null && !athleteAccessService.isAccessAllowed(user.getAthleteId())) {
			throw new InvalidTokenException("Acesso do atleta revogado");
		}
		if (isCoach(user) && !coachService.isCoachAccessAllowed(user.getId())) {
			throw new InvalidTokenException("Acesso do coach revogado");
		}
		return issueTokens(user);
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
		String role = primaryRole(user);
		return new AuthTokens(tokenService.issueAccessToken(user, role), tokenService.issueRefreshToken(user),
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
		return roleRepository.findByName(name).orElseGet(() -> roleRepository.save(Role.create(name, permissions)));
	}
}
