package com.fitness.procoach.security.application;

import com.fitness.procoach.security.domain.Permission;
import com.fitness.procoach.security.domain.Role;
import com.fitness.procoach.security.domain.RoleRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provisionamento administrativo de credenciais (T-105/US-043). O coach criado
 * pelo admin nasce desabilitado, com senha aleatória inutilizável e papel
 * {@code COACH}; o primeiro acesso só acontece pelo convite de uso único.
 */
@Service
public class AdminAccountService {

	private final UserRepository users;
	private final RoleRepository roles;
	private final PasswordEncoder passwordEncoder;

	public AdminAccountService(UserRepository users, RoleRepository roles, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.roles = roles;
		this.passwordEncoder = passwordEncoder;
	}

	/** Conta provisionada; o chamador ainda cria o Coach e o convite. */
	public record ProvisionedAccount(UUID userId, String email) {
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
}
