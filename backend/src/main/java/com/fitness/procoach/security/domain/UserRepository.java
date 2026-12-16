package com.fitness.procoach.security.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

	User save(User user);

	Optional<User> findById(UUID id);

	Optional<User> findByUsername(String username);

	/** Existe credencial com este username (case-insensitive)? */
	boolean existsByUsernameIgnoreCase(String username);

	Optional<User> findByEmail(String email);

	/**
	 * Existe credencial com este e-mail, comparando sem diferenciar maiúsculas de
	 * minúsculas (T-096: dedupe de atleta por e-mail). E-mails são
	 * case-insensitive por convenção.
	 */
	boolean existsByEmailIgnoreCase(String email);

	List<User> findAll();

	/** Existe credencial com este papel? Usado pelo bootstrap do admin (T-102). */
	boolean existsByRoleId(UUID roleId);

	/** Já existe credencial vinculada a este atleta? */
	boolean existsByAthleteId(UUID athleteId);

	/** Credencial vinculada ao atleta, se ele já criou o acesso. */
	Optional<User> findByAthleteId(UUID athleteId);

	/** Credenciais por id em lote — evita N+1 no painel admin (T-104). */
	List<User> findAllByIdIn(Collection<UUID> ids);

	/** Quantidade de credenciais com o papel informado (contagem de admins). */
	long countByRoleId(UUID roleId);
}
