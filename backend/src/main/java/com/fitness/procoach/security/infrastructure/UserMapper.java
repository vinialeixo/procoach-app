package com.fitness.procoach.security.infrastructure;

import com.fitness.procoach.security.domain.User;

final class UserMapper {

	private UserMapper() {
	}

	static UserJpaEntity toEntity(User user) {
		UserJpaEntity entity = new UserJpaEntity();
		entity.setId(user.getId());
		entity.setUsername(user.getUsername());
		entity.setEmail(user.getEmail());
		entity.setPasswordHash(user.getPasswordHash());
		entity.setEnabled(user.isEnabled());
		entity.setRoleIds(new java.util.HashSet<>(user.getRoleIds()));
		entity.setAthleteId(user.getAthleteId());
		entity.setMfaEnabled(user.isMfaEnabled());
		entity.setMfaSecret(user.getMfaSecret());
		entity.setMustChangePassword(user.isMustChangePassword());
		entity.setPasswordChangedAt(user.getPasswordChangedAt());
		entity.setCreatedAt(user.getCreatedAt());
		entity.setUpdatedAt(user.getUpdatedAt());
		entity.setVersion(user.getVersion());
		return entity;
	}

	static User toDomain(UserJpaEntity entity) {
		return User.reconstruct(entity.getId(), entity.getUsername(), entity.getEmail(), entity.getPasswordHash(),
				entity.isEnabled(), entity.getRoleIds(), entity.getAthleteId(), entity.isMfaEnabled(),
				entity.getMfaSecret(), entity.isMustChangePassword(), entity.getPasswordChangedAt(),
				entity.getCreatedAt(), entity.getUpdatedAt(), entity.getVersion());
	}
}
