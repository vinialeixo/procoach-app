package com.fitness.procoach.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.coach.domain.Coach;
import com.fitness.procoach.coach.domain.CoachRepository;
import com.fitness.procoach.security.application.AdminBootstrapService;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.application.InvalidCredentialsException;
import com.fitness.procoach.security.application.InvalidTokenException;
import com.fitness.procoach.security.application.JwtTokenService;
import com.fitness.procoach.security.application.UserService;
import com.fitness.procoach.security.domain.Permission;
import com.fitness.procoach.security.domain.Role;
import com.fitness.procoach.security.domain.RoleRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;

/**
 * T-102/US-043: papel ADMIN, bootstrap do admin default, login por
 * username/e-mail, troca obrigatória de senha e bloqueio de coach não ativo.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminAccessTest {

	private static final String ADMIN_USERNAME = "admin";
	private static final String ADMIN_EMAIL = "admin@procoach.local";
	private static final String ADMIN_PASSWORD = "procoach";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	@Autowired
	private JwtTokenService jwtTokenService;

	@Autowired
	private AdminBootstrapService adminBootstrapService;

	@Autowired
	private RoleRepository roleRepository;

	@Autowired
	private UserService userService;

	@Autowired
	private CoachRepository coachRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private static String uniqueEmail(String prefix) {
		return prefix + "-" + UUID.randomUUID() + "@test.com";
	}

	private static String bearer(String token) {
		return "Bearer " + token;
	}

	@Test
	void bootstrapCreatesAdminRoleWithManageCoachesPermission() {
		Role admin = roleRepository.findByName(AuthService.ADMIN_ROLE).orElseThrow();

		assertThat(admin.getPermissions()).contains(Permission.MANAGE_COACHES);
		assertThat(admin.isActive()).isTrue();
	}

	@Test
	void bootstrapIsIdempotentWhenAdminAlreadyExists() {
		assertThat(adminBootstrapService.ensureDefaultAdmin(ADMIN_USERNAME, ADMIN_EMAIL, ADMIN_PASSWORD)).isFalse();
	}

	@Test
	void adminLogsInByUsernameAndMustChangePasswordOnFirstAccess() throws Exception {
		mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "%s"}
								""".formatted(ADMIN_USERNAME, ADMIN_PASSWORD)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("ADMIN"))
				.andExpect(jsonPath("$.mustChangePassword").value(true))
				.andExpect(jsonPath("$.athleteId").doesNotExist());
	}

	@Test
	void adminCanAlsoLogInByEmail() {
		AuthService.LoginResult result = authService.login(ADMIN_EMAIL, ADMIN_PASSWORD);

		assertThat(result.mfaRequired()).isFalse();
		assertThat(result.tokens().role()).isEqualTo(AuthService.ADMIN_ROLE);
		assertThat(result.tokens().mustChangePassword()).isTrue();
		assertThat(jwtTokenService.parse(result.tokens().accessToken()).getClaimAsBoolean("mustChangePassword"))
				.isTrue();
	}

	@Test
	void primaryRolePrefersAdminOverCoach() {
		String email = uniqueEmail("coach-admin");
		AuthService.CoachRegistration coach = authService.registerCoach("Coach Admin", email, "senha123!");
		Role admin = roleRepository.findByName(AuthService.ADMIN_ROLE).orElseThrow();
		userService.assignRole(coach.userId(), admin.getId());

		AuthService.LoginResult login = authService.login(email, "senha123!");

		assertThat(login.tokens().role()).isEqualTo(AuthService.ADMIN_ROLE);
	}

	@Test
	void adminWithDefaultPasswordCannotUseAdminApi() throws Exception {
		String adminToken = authService.login(ADMIN_USERNAME, ADMIN_PASSWORD).tokens().accessToken();

		mockMvc.perform(get("/api/v1/admin/coaches").header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
	}

	@Test
	void ownPasswordChangeIsNotBlockedByMustChangePassword() throws Exception {
		String adminToken = authService.login(ADMIN_USERNAME, ADMIN_PASSWORD).tokens().accessToken();

		// A troca da própria senha é a exceção do filtro; sem controller ainda
		// (T-106) a rota cai em 404, mas jamais no 403 PASSWORD_CHANGE_REQUIRED.
		mockMvc.perform(put("/api/v1/admin/me/password").header("Authorization", bearer(adminToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"currentPassword": "procoach", "newPassword": "novaSenha123!"}
								"""))
				.andExpect(status().isNotFound());
	}

	@Test
	void adminWithoutPendingPasswordChangeCanReachAdminApi() throws Exception {
		Role adminRole = roleRepository.findByName(AuthService.ADMIN_ROLE).orElseThrow();
		String username = "admin-" + UUID.randomUUID();
		User admin = User.create(username, uniqueEmail("admin-sem-troca"),
				passwordEncoder.encode("senha123!"), Set.of(adminRole.getId()), false);
		userRepository.save(admin);
		String adminToken = authService.login(username, "senha123!").tokens().accessToken();

		// Passa pelo filtro; como a API administrativa ainda não existe (T-104),
		// a ausência de handler é 404 — nunca o 403 de troca de senha pendente.
		mockMvc.perform(get("/api/v1/admin/coaches").header("Authorization", bearer(adminToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	void adminCannotUseCoachEndpoints() throws Exception {
		String adminToken = authService.login(ADMIN_USERNAME, ADMIN_PASSWORD).tokens().accessToken();

		mockMvc.perform(post("/api/v1/athletes").header("Authorization", bearer(adminToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Atleta X", "sex": "MALE", "birthDate": "2000-01-01",
								 "height": 175.0, "weight": 70.0, "goal": "MAINTENANCE"}
								"""))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/athletes").header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
	}

	@Test
	void suspendedCoachCannotLoginOrRefreshToken() {
		String email = uniqueEmail("coach-suspenso");
		AuthService.CoachRegistration registration = authService.registerCoach("Coach Suspenso", email, "senha123!");
		Coach coach = coachRepository.findByUserId(registration.userId()).orElseThrow();
		coach.suspend();
		coachRepository.save(coach);

		assertThatThrownBy(() -> authService.login(email, "senha123!"))
				.isInstanceOf(InvalidCredentialsException.class);
		assertThatThrownBy(() -> authService.refresh(registration.tokens().refreshToken()))
				.isInstanceOf(InvalidTokenException.class);
	}

	@Test
	void cancelledCoachCannotLogin() {
		String email = uniqueEmail("coach-cancelado");
		AuthService.CoachRegistration registration = authService.registerCoach("Coach Cancelado", email, "senha123!");
		Coach coach = coachRepository.findByUserId(registration.userId()).orElseThrow();
		coach.cancel();
		coachRepository.save(coach);

		assertThatThrownBy(() -> authService.login(email, "senha123!"))
				.isInstanceOf(InvalidCredentialsException.class);
	}
}
