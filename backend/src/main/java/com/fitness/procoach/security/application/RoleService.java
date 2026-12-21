package com.fitness.procoach.security.application;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fitness.procoach.security.domain.Permission;
import com.fitness.procoach.security.domain.Role;
import com.fitness.procoach.security.domain.RoleRepository;

@Service
public class RoleService {

	private final RoleRepository roleRepository;
	private final TransactionTemplate requiresNewTransactionTemplate;

	public RoleService(RoleRepository roleRepository, PlatformTransactionManager transactionManager) {
		this.roleRepository = roleRepository;
		this.requiresNewTransactionTemplate = new TransactionTemplate(transactionManager);
		this.requiresNewTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	/**
	 * Garante a existência da role de forma idempotente sob concorrência:
	 * se não existir, tenta criá-la em uma transação independente ({@code REQUIRES_NEW}).
	 * Caso outra transação concorrente crie a mesma role antes do commit, a violação de
	 * unicidade ({@link DataIntegrityViolationException}) é tratada como condição benigna
	 * e a role já persistida é relida do banco.
	 */
	public Role findOrCreateRole(String name, Set<Permission> permissions) {
		return roleRepository.findByName(name).orElseGet(() -> createRoleIdempotently(name, permissions));
	}

	private Role createRoleIdempotently(String name, Set<Permission> permissions) {
		try {
			return requiresNewTransactionTemplate.execute(status -> roleRepository.findByName(name)
					.orElseGet(() -> roleRepository.save(Role.create(name, permissions))));
		} catch (DataIntegrityViolationException ex) {
			return roleRepository.findByName(name).orElseThrow(() -> ex);
		}
	}

	@Transactional
	public Role createRole(String name, Set<Permission> permissions) {
		Role role = Role.create(name, permissions);
		return roleRepository.save(role);
	}

	@Transactional
	public Role addPermission(UUID roleId, Permission permission) {
		Role role = roleRepository.findById(roleId)
				.orElseThrow(() -> new IllegalArgumentException("Role inexistente: " + roleId));
		role.addPermission(permission);
		return roleRepository.save(role);
	}

	@Transactional(readOnly = true)
	public Optional<Role> findById(UUID id) {
		return roleRepository.findById(id);
	}

	@Transactional(readOnly = true)
	public List<Role> findAll() {
		return roleRepository.findAll();
	}
}
