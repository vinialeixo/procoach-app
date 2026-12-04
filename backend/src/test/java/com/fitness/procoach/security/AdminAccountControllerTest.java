package com.fitness.procoach.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.audit.domain.AuditLog;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.application.InvalidTokenException;
import com.fitness.procoach.security.domain.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * T-106/US-043: gestão de admins (listar/criar), troca da própria senha com
 * senha atual, reset por outro admin, invalidação de refresh e auditoria.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminAccountControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private AuditService auditService;

	private static String unique(String prefix) {
		return prefix + "-" + UUID.randomUUID();
	}

	private static String bearer(String token) {
		return "Bearer " + token;
	}

	private String defaultAdminToken() {
		return authService.login("admin", "procoach").tokens().accessToken();
	}

	private UUID defaultAdminId() {
		return userRepository.findByUsername("admin").orElseThrow().getId();
	}

	private record CreatedAdmin(UUID id, String username, String email) {
	}

	private CreatedAdmin createAdmin(String username, String email, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(defaultAdminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"" + username + "\",\"email\":\"" + email
								+ "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		String body = result.getResponse().getContentAsString();
		return new CreatedAdmin(UUID.fromString(JsonPath.read(body, "$.id")), username, email);
	}

	@Test
	void createsAndListsAdminsWithSpecificDuplicateCodesAndAudit() throws Exception {
		String username = unique("admin-t106");
		String email = username + "@test.com";
		String password = "Inicial123!";
		CreatedAdmin created = createAdmin(username, email, password);

		mockMvc.perform(get("/api/v1/admin/admins").header("Authorization", bearer(defaultAdminToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == '" + created.id() + "')].username").value(username))
				.andExpect(jsonPath("$[?(@.id == '" + created.id() + "')].mustChangePassword").value(true))
				.andExpect(jsonPath("$[?(@.id == '" + created.id() + "')].enabled").value(true));

		mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(defaultAdminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"" + username + "\",\"email\":\"" + unique("outro")
								+ "@test.com\",\"password\":\"Senha123!\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("USERNAME_IN_USE"));

		mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(defaultAdminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"" + unique("outro-admin") + "\",\"email\":\"" + email
								+ "\",\"password\":\"Senha123!\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EMAIL_IN_USE"));

		List<AuditLog> events = auditService.findAll();
		assertThat(events).anyMatch(e -> e.getEventType().equals("ADMIN_CREATED")
				&& e.getAggregateId().equals(created.id())
				&& e.getActorId().equals(defaultAdminId())
				&& e.getData().contains(username));
	}

	@Test
	void passwordNeverAppearsInResponses() throws Exception {
		String username = unique("admin-sem-senha");
		String password = "Segredo123!";

		MvcResult created = mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(defaultAdminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"" + username + "\",\"email\":\"" + username
								+ "@test.com\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isCreated())
				.andReturn();

		assertThat(created.getResponse().getContentAsString()).doesNotContain(password).doesNotContain("passwordHash");
	}

	@Test
	void onlyAdminAccessesAdminAccountEndpoints() throws Exception {
		String coachToken = authService.registerCoach("Coach Sem Admin", unique("coach-t106") + "@test.com",
				"senha123!").tokens().accessToken();
		String athleteToken = authService.registerAthleteCredential(unique("athlete-t106") + "@test.com",
				"senha123!", UUID.randomUUID()).tokens().accessToken();

		mockMvc.perform(get("/api/v1/admin/admins").header("Authorization", bearer(coachToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/admin/admins").header("Authorization", bearer(athleteToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"intruso\",\"email\":\"intruso@test.com\",\"password\":\"Senha123!\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void ownPasswordChangeRequiresCurrentPasswordAndRejectsDefault() throws Exception {
		String username = unique("admin-propria-senha");
		String initialPassword = "Inicial123!";
		CreatedAdmin admin = createAdmin(username, username + "@test.com", initialPassword);
		String token = authService.login(username, initialPassword).tokens().accessToken();

		mockMvc.perform(put("/api/v1/admin/me/password")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"errada\",\"newPassword\":\"NovaSenha123!\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));

		mockMvc.perform(put("/api/v1/admin/me/password")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"" + initialPassword + "\",\"newPassword\":\"procoach\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));

		mockMvc.perform(put("/api/v1/admin/me/password")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"" + initialPassword + "\",\"newPassword\":\"NovaSenha123!\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("ADMIN"))
				.andExpect(jsonPath("$.mustChangePassword").value(false))
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.refreshToken").isNotEmpty());

		assertThat(authService.login(username, "NovaSenha123!").tokens().role()).isEqualTo("ADMIN");
		assertThatThrownBy(() -> authService.login(username, initialPassword))
				.isInstanceOf(com.fitness.procoach.security.application.InvalidCredentialsException.class);

		assertThat(auditService.findAll()).anyMatch(e -> e.getEventType().equals("ADMIN_PASSWORD_CHANGED")
				&& e.getAggregateId().equals(admin.id())
				&& e.getActorId().equals(admin.id()));
	}

	@Test
	void resetByAnotherAdminInvalidatesRefreshTokensAndIsAudited() throws Exception {
		String username = unique("admin-reset");
		String initialPassword = "Inicial123!";
		CreatedAdmin target = createAdmin(username, username + "@test.com", initialPassword);
		String oldRefreshToken = authService.login(username, initialPassword).tokens().refreshToken();

		// O claim iat tem precisão de segundos; garante que o token é anterior ao reset.
		Thread.sleep(1100);

		MvcResult reset = mockMvc.perform(put("/api/v1/admin/admins/{userId}/password", target.id())
						.header("Authorization", bearer(defaultAdminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"newPassword\":\"ResetSenha123!\"}"))
				.andExpect(status().isNoContent())
				.andReturn();
		assertThat(reset.getResponse().getContentAsString()).doesNotContain("ResetSenha123!");

		assertThatThrownBy(() -> authService.refresh(oldRefreshToken))
				.isInstanceOf(InvalidTokenException.class);
		assertThat(authService.login(username, "ResetSenha123!").tokens().role()).isEqualTo("ADMIN");
		assertThatThrownBy(() -> authService.login(username, initialPassword))
				.isInstanceOf(com.fitness.procoach.security.application.InvalidCredentialsException.class);

		assertThat(auditService.findAll()).anyMatch(e -> e.getEventType().equals("ADMIN_PASSWORD_RESET")
				&& e.getAggregateId().equals(target.id())
				&& e.getActorId().equals(defaultAdminId()));
	}

	@Test
	void resetOnOwnAccountIsRejected() throws Exception {
		String username = unique("admin-auto-reset");
		CreatedAdmin admin = createAdmin(username, username + "@test.com", "Inicial123!");
		String token = authService.login(username, "Inicial123!").tokens().accessToken();

		mockMvc.perform(put("/api/v1/admin/admins/{userId}/password", admin.id())
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"newPassword\":\"OutraSenha123!\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("SELF_PASSWORD_RESET_NOT_ALLOWED"));
	}

	@Test
	void resetOfUnknownAdminReturnsNotFound() throws Exception {
		mockMvc.perform(put("/api/v1/admin/admins/{userId}/password", UUID.randomUUID())
						.header("Authorization", bearer(defaultAdminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"newPassword\":\"OutraSenha123!\"}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("ADMIN_NOT_FOUND"));
	}
}
