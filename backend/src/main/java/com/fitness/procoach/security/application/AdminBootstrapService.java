package com.fitness.procoach.security.application;

import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.security.domain.Permission;
import com.fitness.procoach.security.domain.Role;
import com.fitness.procoach.security.domain.RoleRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;

/**
 * Bootstrap do administrador default (T-102/US-043): cria o papel {@code ADMIN}
 * com a permissão {@code MANAGE_COACHES} e a conta {@code admin}/{@code procoach}
 * apenas quando ainda não existe nenhum admin. A conta nasce com
 * {@code mustChangePassword=true}, exigindo a troca no primeiro login.
 *
 * <p>Idempotente: reiniciar a aplicação (ou subir outra instância) não recria
 * nem sobrescreve a conta existente.</p>
 */
@Service
public class AdminBootstrapService {

	private static final Set<Permission> ADMIN_PERMISSIONS = Set.of(Permission.MANAGE_COACHES,
			Permission.MANAGE_USERS, Permission.MANAGE_ROLES);

	private final UserRepository userRepository;
	private final RoleRepository roleRepository;
	private final PasswordEncoder passwordEncoder;
	private final AuditService auditService;

	public AdminBootstrapService(UserRepository userRepository, RoleRepository roleRepository,
			PasswordEncoder passwordEncoder, AuditService auditService) {
		this.userRepository = userRepository;
		this.roleRepository = roleRepository;
		this.passwordEncoder = passwordEncoder;
		this.auditService = auditService;
	}

	/**
	 * Garante o papel ADMIN e, se não houver nenhum usuário com ele, cria o admin
	 * default. Devolve {@code true} só quando a conta default foi criada.
	 */
	@Transactional
	public boolean ensureDefaultAdmin(String username, String email, String rawPassword) {
		Role adminRole = roleRepository.findByName(AuthService.ADMIN_ROLE)
				.orElseGet(() -> roleRepository.save(Role.create(AuthService.ADMIN_ROLE, ADMIN_PERMISSIONS)));
		if (userRepository.existsByRoleId(adminRole.getId())) {
			return false;
		}
		// Não sobrescreve uma conta preexistente com o mesmo username/e-mail: o
		// bootstrap só cria o default se o caminho estiver livre.
		if (userRepository.findByUsername(username).isPresent() || userRepository.findByEmail(email).isPresent()) {
			return false;
		}
		User admin = User.create(username, email, passwordEncoder.encode(rawPassword), Set.of(adminRole.getId()), true);
		User saved = userRepository.save(admin);
		auditService.record("User", saved.getId(), "ADMIN_BOOTSTRAPPED", saved.getId(),
				AuditData.of("username", username, "mustChangePassword", true));
		return true;
	}
}
