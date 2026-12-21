package com.fitness.procoach.security.application;

import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.security.domain.Permission;
import com.fitness.procoach.security.domain.Role;
import com.fitness.procoach.security.domain.RoleRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provisionamento administrativo de credenciais (T-105/T-106, US-043). Além do
 * coach criado por convite (T-105), concentra a gestão de contas de
 * administrador: listagem, criação, troca da própria senha e reset por outro
 * admin, sempre com auditoria na mesma transação.
 */
@Service
public class AdminAccountService {

	/** Senha default do primeiro admin; não pode ser reutilizada após a troca. */
	static final String DEFAULT_ADMIN_PASSWORD = "procoach";

	private static final Set<Permission> ADMIN_PERMISSIONS = Set.of(Permission.MANAGE_COACHES,
			Permission.MANAGE_USERS, Permission.MANAGE_ROLES);

	private final UserRepository users;
	private final RoleRepository roles;
	private final PasswordEncoder passwordEncoder;
	private final AuditService auditService;
	private final AuthService authService;

	public AdminAccountService(UserRepository users, RoleRepository roles, PasswordEncoder passwordEncoder,
			AuditService auditService, AuthService authService) {
		this.users = users;
		this.roles = roles;
		this.passwordEncoder = passwordEncoder;
		this.auditService = auditService;
		this.authService = authService;
	}

	/** Conta provisionada; o chamador ainda cria o Coach e o convite. */
	public record ProvisionedAccount(UUID userId, String email) {
	}

	/** Visão administrativa de uma conta; nunca inclui hash nem senha em claro. */
	public record AdminSummary(UUID id, String username, String email, boolean enabled, boolean mustChangePassword,
			Instant createdAt) {
	}

	/**
	 * Cria o {@link User} do coach desabilitado com papel {@code COACH}. E-mail
	 * duplicado (case-insensitive) lança {@link EmailAlreadyRegisteredException}.
	 */
	@Transactional
	public ProvisionedAccount provisionCoach(String email) {
		String cleanEmail = requireEmail(email);
		if (users.existsByEmailIgnoreCase(cleanEmail)) {
			throw new EmailAlreadyRegisteredException(cleanEmail);
		}
		Role coach = roles.findByName(AuthService.COACH_ROLE)
				.orElseGet(() -> roles.save(Role.create(AuthService.COACH_ROLE,
						Set.of(Permission.MANAGE_ATHLETES, Permission.MANAGE_PROTOCOLS))));
		// Senha aleatória e descartada: o acesso só é habilitado no aceite do convite.
		User user = User.create(cleanEmail, cleanEmail,
				passwordEncoder.encode(UUID.randomUUID().toString()), Set.of(coach.getId()));
		user.disable();
		User saved = users.save(user);
		return new ProvisionedAccount(saved.getId(), saved.getEmail());
	}

	/** Lista as contas com papel {@code ADMIN} (leitura, sem auditoria — BR-ADM-13). */
	@Transactional(readOnly = true)
	public List<AdminSummary> listAdmins() {
		UUID adminRoleId = roles.findByName(AuthService.ADMIN_ROLE).map(Role::getId).orElse(null);
		if (adminRoleId == null) {
			return List.of();
		}
		return users.findAll().stream()
				.filter(user -> user.getRoleIds().contains(adminRoleId))
				.sorted(Comparator.comparing(User::getUsername, String.CASE_INSENSITIVE_ORDER))
				.map(AdminAccountService::summary)
				.toList();
	}

	/**
	 * Cria outro administrador habilitado, com {@code mustChangePassword=true}.
	 * Username e e-mail são únicos (409) e a senha inicial precisa ter 8–72
	 * caracteres.
	 */
	@Transactional
	public AdminSummary createAdmin(UUID actingAdminId, String username, String email, String rawPassword) {
		String cleanUsername = requireUsername(username);
		String cleanEmail = requireEmail(email);
		requireNewPassword(rawPassword, true);
		if (users.existsByUsernameIgnoreCase(cleanUsername)) {
			throw new UsernameAlreadyInUseException(cleanUsername);
		}
		if (users.existsByEmailIgnoreCase(cleanEmail)) {
			throw new EmailAlreadyRegisteredException(cleanEmail);
		}
		Role adminRole = findOrCreateAdminRole();
		User admin = User.create(cleanUsername, cleanEmail, passwordEncoder.encode(rawPassword),
				Set.of(adminRole.getId()), true);
		User saved = users.save(admin);
		auditService.record("User", saved.getId(), "ADMIN_CREATED", actingAdminId,
				AuditData.of("username", saved.getUsername(), "email", saved.getEmail(),
						"mustChangePassword", true));
		return summary(saved);
	}

	/**
	 * Troca a senha da própria conta: exige a senha atual e devolve uma sessão
	 * nova. A senha default {@code procoach} não pode ser reutilizada.
	 */
	@Transactional
	public AuthTokens changeOwnPassword(UUID adminUserId, String currentPassword, String newPassword) {
		User admin = findAdmin(adminUserId);
		if (currentPassword == null || currentPassword.isBlank()
				|| !passwordEncoder.matches(currentPassword, admin.getPasswordHash())) {
			throw new InvalidPasswordException("A senha atual é obrigatória e deve estar correta");
		}
		requireNewPassword(newPassword, true);
		admin.changePassword(passwordEncoder.encode(newPassword));
		User saved = users.save(admin);
		auditService.record("User", saved.getId(), "ADMIN_PASSWORD_CHANGED", adminUserId,
				AuditData.of("username", saved.getUsername()));
		return authService.issueSession(saved);
	}

	/**
	 * Reseta a senha de outro administrador. Não é permitido usar este caminho na
	 * própria conta (a troca exige a senha atual). A âncora
	 * {@code passwordChangedAt} invalida refresh tokens emitidos antes do reset.
	 */
	@Transactional
	public void resetPassword(UUID actingAdminId, UUID targetAdminId, String newPassword) {
		if (actingAdminId.equals(targetAdminId)) {
			throw new SelfPasswordResetException();
		}
		User target = findAdmin(targetAdminId);
		requireNewPassword(newPassword, true);
		target.changePassword(passwordEncoder.encode(newPassword));
		User saved = users.save(target);
		auditService.record("User", saved.getId(), "ADMIN_PASSWORD_RESET", actingAdminId,
				AuditData.of("username", saved.getUsername()));
	}

	private User findAdmin(UUID userId) {
		return users.findById(userId)
				.filter(user -> user.isEnabled() && user.getRoleIds().contains(adminRoleIdOrFail()))
				.orElseThrow(AdminAccountNotFoundException::new);
	}

	private UUID adminRoleIdOrFail() {
		return roles.findByName(AuthService.ADMIN_ROLE).map(Role::getId)
				.orElseThrow(AdminAccountNotFoundException::new);
	}

	private Role findOrCreateAdminRole() {
		return roles.findByName(AuthService.ADMIN_ROLE)
				.orElseGet(() -> roles.save(Role.create(AuthService.ADMIN_ROLE, ADMIN_PERMISSIONS)));
	}

	private static AdminSummary summary(User user) {
		return new AdminSummary(user.getId(), user.getUsername(), user.getEmail(), user.isEnabled(),
				user.isMustChangePassword(), user.getCreatedAt());
	}

	private static String requireUsername(String username) {
		if (username == null || username.isBlank()) {
			throw new IllegalArgumentException("Usuário é obrigatório");
		}
		String trimmed = username.trim();
		if (trimmed.length() > 100) {
			throw new IllegalArgumentException("Usuário deve ter no máximo 100 caracteres");
		}
		return trimmed;
	}

	private static String requireEmail(String email) {
		if (email == null || email.isBlank()) {
			throw new IllegalArgumentException("E-mail é obrigatório");
		}
		String trimmed = email.trim();
		if (!trimmed.contains("@") || trimmed.length() > 180) {
			throw new IllegalArgumentException("E-mail inválido");
		}
		return trimmed;
	}

	/** Nova senha: 8–72 caracteres e nunca a senha default {@code procoach}. */
	private static void requireNewPassword(String password, boolean rejectDefault) {
		if (password == null || password.isBlank() || password.length() < 8 || password.length() > 72) {
			throw new InvalidPasswordException("Senha deve ter entre 8 e 72 caracteres");
		}
		PasswordPolicy.validateBcryptLimit(password);
		if (rejectDefault && DEFAULT_ADMIN_PASSWORD.equalsIgnoreCase(password)) {
			throw new InvalidPasswordException("A senha padrão procoach não pode ser reutilizada");
		}
	}
}
