package com.fitness.procoach.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.application.RoleService;
import com.fitness.procoach.security.domain.Permission;
import com.fitness.procoach.security.domain.Role;

/**
 * Testes de concorrência para criação idempotente da role {@code COACH} no
 * registro simultâneo de coaches (issue #213).
 */
@SpringBootTest(classes = ProcoachApplication.class)
@Import(TestcontainersConfiguration.class)
class ConcurrentCoachRoleRegistrationTest {

	@Autowired
	private AuthService authService;

	@Autowired
	private RoleService roleService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void concurrentRegisterCoachWithoutExistingCoachRoleBothSucceed() throws Exception {
		// Garante base sem a role COACH para reproduzir a corrida de inserção (23505 em role.name).
		jdbcTemplate.update(
				"DELETE FROM user_role WHERE role_id IN (SELECT id FROM role WHERE name = ?)",
				AuthService.COACH_ROLE);
		jdbcTemplate.update(
				"DELETE FROM role_permission WHERE role_id IN (SELECT id FROM role WHERE name = ?)",
				AuthService.COACH_ROLE);
		jdbcTemplate.update("DELETE FROM role WHERE name = ?", AuthService.COACH_ROLE);

		int threads = 2;
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(threads);
		try {
			List<Future<AuthService.CoachRegistration>> futures = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				int index = i;
				String email = "concurrent-coach-" + index + "-" + UUID.randomUUID() + "@test.com";
				futures.add(executor.submit(() -> {
					ready.countDown();
					assertTrue(start.await(5, TimeUnit.SECONDS));
					return authService.registerCoach("Coach Concorrente " + index, email, "senha123!");
				}));
			}

			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();

			Set<UUID> createdUserIds = new HashSet<>();
			for (Future<AuthService.CoachRegistration> future : futures) {
				AuthService.CoachRegistration registration = future.get(15, TimeUnit.SECONDS);
				assertNotNull(registration.userId());
				assertNotNull(registration.tokens().accessToken());
				assertEquals(AuthService.COACH_ROLE, registration.tokens().role());
				createdUserIds.add(registration.userId());
			}

			assertEquals(threads, createdUserIds.size());
			Integer roleCount = jdbcTemplate.queryForObject(
					"SELECT COUNT(*) FROM role WHERE name = ?", Integer.class, AuthService.COACH_ROLE);
			assertEquals(1, roleCount);
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	void concurrentFindOrCreateRoleIsIdempotent() throws Exception {
		String roleName = "CONCURRENT_ROLE_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
		int threads = 4;
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(threads);
		try {
			List<Future<Role>> futures = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				futures.add(executor.submit(() -> {
					ready.countDown();
					assertTrue(start.await(5, TimeUnit.SECONDS));
					return roleService.findOrCreateRole(roleName, Set.of(Permission.MANAGE_ATHLETES));
				}));
			}

			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();

			Set<UUID> roleIds = new HashSet<>();
			for (Future<Role> future : futures) {
				Role role = future.get(15, TimeUnit.SECONDS);
				assertNotNull(role);
				assertEquals(roleName, role.getName());
				roleIds.add(role.getId());
			}

			assertEquals(1, roleIds.size());
		} finally {
			executor.shutdownNow();
		}
	}
}
