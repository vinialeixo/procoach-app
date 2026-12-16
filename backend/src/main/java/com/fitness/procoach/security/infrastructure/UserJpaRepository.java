package com.fitness.procoach.security.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserJpaRepository extends JpaRepository<UserJpaEntity, UUID> {

	Optional<UserJpaEntity> findByUsername(String username);

	boolean existsByUsernameIgnoreCase(String username);

	Optional<UserJpaEntity> findByEmail(String email);

	boolean existsByEmailIgnoreCase(String email);

	boolean existsByAthleteId(UUID athleteId);

	Optional<UserJpaEntity> findByAthleteId(UUID athleteId);

	@Query("select count(u) > 0 from UserJpaEntity u where :roleId member of u.roleIds")
	boolean existsByRoleId(@Param("roleId") UUID roleId);

	List<UserJpaEntity> findAllByIdIn(Collection<UUID> ids);

	@Query("select count(u) from UserJpaEntity u where :roleId member of u.roleIds")
	long countByRoleId(@Param("roleId") UUID roleId);
}
