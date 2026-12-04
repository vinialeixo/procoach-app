package com.fitness.procoach.security.application;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fitness.procoach.security.domain.RoleRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;

@Service
public class UserService {

	private final UserRepository userRepository;
	private final RoleRepository roleRepository;

	public UserService(UserRepository userRepository, RoleRepository roleRepository) {
		this.userRepository = userRepository;
		this.roleRepository = roleRepository;
	}

	@Transactional
	public User createUser(String username, String email, String passwordHash, Set<UUID> roleIds) {
		for (UUID roleId : roleIds) {
			if (roleRepository.findById(roleId).isEmpty()) {
				throw new IllegalArgumentException("Role inexistente: " + roleId);
			}
		}
		User user = User.create(username, email, passwordHash, roleIds);
		return userRepository.save(user);
	}

	@Transactional
	public User assignRole(UUID userId, UUID roleId) {
		User user = userRepository.findById(userId)
				.orElseThrow(() -> new IllegalArgumentException("Usuário inexistente: " + userId));
		if (roleRepository.findById(roleId).isEmpty()) {
			throw new IllegalArgumentException("Role inexistente: " + roleId);
		}
		user.assignRole(roleId);
		return userRepository.save(user);
	}

	@Transactional(readOnly = true)
	public Optional<User> findById(UUID id) {
		return userRepository.findById(id);
	}

	@Transactional(readOnly = true)
	public List<User> findAll() {
		return userRepository.findAll();
	}

	/**
	 * E-mails das credenciais por id, em lote (T-104/US-043) — evita N+1 na
	 * listagem administrativa de coaches.
	 */
	@Transactional(readOnly = true)
	public Map<UUID, String> emailsByUserIds(Collection<UUID> userIds) {
		return summariesByUserIds(userIds).entrySet().stream()
				.collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
						entry -> entry.getValue().email(), (a, b) -> a, LinkedHashMap::new));
	}

	/** Estado de habilitação das credenciais por id, em lote (T-104/US-043). */
	@Transactional(readOnly = true)
	public Map<UUID, Boolean> enabledByUserIds(Collection<UUID> userIds) {
		return summariesByUserIds(userIds).entrySet().stream()
				.collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
						entry -> entry.getValue().enabled(), (a, b) -> a, LinkedHashMap::new));
	}

	/** Quantidade de administradores (KPI do painel admin — T-104). */
	@Transactional(readOnly = true)
	public long countAdmins() {
		return roleRepository.findByName(AuthService.ADMIN_ROLE)
				.map(role -> userRepository.countByRoleId(role.getId()))
				.orElse(0L);
	}

	private Map<UUID, UserSummary> summariesByUserIds(Collection<UUID> userIds) {
		Map<UUID, UserSummary> summaries = new LinkedHashMap<>();
		if (userIds == null || userIds.isEmpty()) {
			return summaries;
		}
		for (User user : userRepository.findAllByIdIn(userIds)) {
			summaries.put(user.getId(), new UserSummary(user.getId(), user.getEmail(), user.isEnabled()));
		}
		return summaries;
	}

	public record UserSummary(UUID id, String email, boolean enabled) {
	}
}
