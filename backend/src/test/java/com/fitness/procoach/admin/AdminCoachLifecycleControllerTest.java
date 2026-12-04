package com.fitness.procoach.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.athlete.application.AthleteApplicationService;
import com.fitness.procoach.athlete.application.AthleteApplicationService.RegisterAthleteCommand;
import com.fitness.procoach.athlete.domain.Goal;
import com.fitness.procoach.athlete.domain.Sex;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.audit.domain.AuditLog;
import com.fitness.procoach.coach.domain.Coach;
import com.fitness.procoach.coach.domain.CoachRepository;
import com.fitness.procoach.coach.domain.CoachStatus;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.domain.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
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
 * T-105/US-043: criação de coach por convite, reenvio/revogação e ciclo de vida
 * (suspender/reativar/arquivar) com auditoria e bloqueio por atletas ativos.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminCoachLifecycleControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	@Autowired
	private CoachRepository coachRepository;

	@Autowired
	private AthleteApplicationService athleteService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private AuditService auditService;

	private static String unique(String prefix) {
		return prefix + "-" + UUID.randomUUID();
	}

	private String adminToken() {
		return authService.login("admin", "procoach").tokens().accessToken();
	}

	private UUID adminUserId() {
		return userRepository.findByUsername("admin").orElseThrow().getId();
	}

	private record Created(UUID coachId, UUID userId, String email, String token) {
	}

	private Created createCoach(String name) throws Exception {
		String email = unique("coach-t105") + "@test.com";
		MvcResult result = mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", "Bearer " + adminToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		String body = result.getResponse().getContentAsString();
		return new Created(UUID.fromString(JsonPath.read(body, "$.coachId")),
				UUID.fromString(JsonPath.read(body, "$.userId")), JsonPath.read(body, "$.email"),
				JsonPath.read(body, "$.invite.token"));
	}

	private void changeStatus(UUID coachId, String status, String reason) throws Exception {
		mockMvc.perform(post("/api/v1/admin/coaches/{coachId}/status", coachId)
						.header("Authorization", "Bearer " + adminToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"" + status + "\",\"reason\":\"" + reason + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(status));
	}

	@Test
	void createReturnsInviteOnceWithDisabledUserCoachAndAudit() throws Exception {
		Created created = createCoach(unique("Coach Criado"));

		assertThat(created.token()).isNotBlank();
		Coach coach = coachRepository.findById(com.fitness.procoach.coach.domain.CoachId.of(created.coachId()))
				.orElseThrow();
		assertThat(coach.status()).isEqualTo(CoachStatus.ACTIVE);
		assertThat(coach.userId()).isEqualTo(created.userId());
		assertThat(userRepository.findById(created.userId()).orElseThrow().isEnabled()).isFalse();

		List<AuditLog> events = auditService.findAll();
		assertThat(events).anyMatch(e -> e.getEventType().equals("COACH_CREATED")
				&& e.getAggregateId().equals(created.coachId()) && e.getActorId().equals(adminUserId()));
		assertThat(events).anyMatch(e -> e.getEventType().equals("COACH_INVITED")
				&& e.getData().contains(created.coachId().toString())
				&& e.getActorId().equals(adminUserId()));

		mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", "Bearer " + adminToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Coach Duplicado\",\"email\":\"" + created.email() + "\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
	}

	@Test
	void lifecycleSuspendsReactivatesAndArchivesWithAudit() throws Exception {
		Created created = createCoach(unique("Coach Ciclo"));

		changeStatus(created.coachId(), "SUSPENDED", "violação de contrato");
		assertThat(coachRepository.findById(
				com.fitness.procoach.coach.domain.CoachId.of(created.coachId())).orElseThrow().status())
				.isEqualTo(CoachStatus.SUSPENDED);
		assertThat(auditService.findAll()).anyMatch(e -> e.getEventType().equals("COACH_SUSPENDED")
				&& e.getAggregateId().equals(created.coachId())
				&& e.getData().contains("violação de contrato"));

		changeStatus(created.coachId(), "ACTIVE", "regularizado");
		assertThat(auditService.findAll()).anyMatch(e -> e.getEventType().equals("COACH_REACTIVATED")
				&& e.getAggregateId().equals(created.coachId()));

		changeStatus(created.coachId(), "SUSPENDED", "reincidência");
		changeStatus(created.coachId(), "CANCELLED", "desligamento");
		assertThat(coachRepository.findById(
				com.fitness.procoach.coach.domain.CoachId.of(created.coachId())).orElseThrow().status())
				.isEqualTo(CoachStatus.CANCELLED);
		assertThat(auditService.findAll()).anyMatch(e -> e.getEventType().equals("COACH_CANCELLED")
				&& e.getAggregateId().equals(created.coachId())
				&& e.getData().contains("desligamento"));

		mockMvc.perform(post("/api/v1/admin/coaches/{coachId}/status", created.coachId())
						.header("Authorization", "Bearer " + adminToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"ACTIVE\",\"reason\":\"não pode\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_COACH_STATUS_TRANSITION"));
	}

	@Test
	void archiveIsBlockedWithActiveAthletesAndNothingChanges() throws Exception {
		Created created = createCoach(unique("Coach Com Atleta"));
		athleteService.register(new RegisterAthleteCommand(created.userId(), "Atleta Ativo", Sex.MALE,
				LocalDate.of(1995, 1, 1), new BigDecimal("175.0"), new BigDecimal("70.0"),
				Goal.HYPERTROPHY, null));

		mockMvc.perform(post("/api/v1/admin/coaches/{coachId}/status", created.coachId())
						.header("Authorization", "Bearer " + adminToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CANCELLED\",\"reason\":\"tentativa\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("COACH_HAS_ACTIVE_ATHLETES"))
				.andExpect(jsonPath("$.activeAthletes").value(1));

		assertThat(coachRepository.findById(
				com.fitness.procoach.coach.domain.CoachId.of(created.coachId())).orElseThrow().status())
				.isEqualTo(CoachStatus.ACTIVE);
		assertThat(auditService.findAll()).noneMatch(e -> e.getEventType().equals("COACH_CANCELLED")
				&& e.getAggregateId().equals(created.coachId()));
	}

	@Test
	void resendRotatesInviteAndRevokeConsumesItWithAudit() throws Exception {
		Created created = createCoach(unique("Coach Convite"));

		MvcResult resend = mockMvc.perform(post("/api/v1/admin/coaches/{coachId}/invites/resend",
						created.coachId()).header("Authorization", "Bearer " + adminToken()))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andReturn();
		String newToken = JsonPath.read(resend.getResponse().getContentAsString(), "$.token");
		assertThat(newToken).isNotEqualTo(created.token());
		assertThat(auditService.findAll()).anyMatch(e -> e.getEventType().equals("COACH_INVITE_RESENT")
				&& e.getData().contains(created.coachId().toString()));

		mockMvc.perform(delete("/api/v1/admin/coaches/{coachId}/invites", created.coachId())
						.header("Authorization", "Bearer " + adminToken()))
				.andExpect(status().isNoContent());
		assertThat(auditService.findAll()).anyMatch(e -> e.getEventType().equals("COACH_INVITE_REVOKED")
				&& e.getData().contains(created.coachId().toString()));

		mockMvc.perform(delete("/api/v1/admin/coaches/{coachId}/invites", created.coachId())
						.header("Authorization", "Bearer " + adminToken()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVITE_NOT_PENDING"));
	}

	@Test
	void writeEndpointsAreAdminOnlyAndNoPhysicalCoachDeleteExists() throws Exception {
		Created created = createCoach(unique("Coach Autorização"));
		String coachToken = authService.registerCoach("Coach Sem Admin", unique("coach-no-admin") + "@test.com",
				"senha123!").tokens().accessToken();

		mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", "Bearer " + coachToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Intruso\",\"email\":\"intruso@test.com\"}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(delete("/api/v1/admin/coaches/{coachId}", created.coachId())
						.header("Authorization", "Bearer " + adminToken()))
				.andExpect(status().isMethodNotAllowed());

		mockMvc.perform(get("/api/v1/admin/coaches/{coachId}", created.coachId())
						.header("Authorization", "Bearer " + adminToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACTIVE"));
	}
}
