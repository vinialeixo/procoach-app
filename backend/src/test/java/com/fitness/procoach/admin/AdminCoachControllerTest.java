package com.fitness.procoach.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.athlete.application.AthleteApplicationService;
import com.fitness.procoach.athlete.application.AthleteApplicationService.RegisterAthleteCommand;
import com.fitness.procoach.athlete.domain.Goal;
import com.fitness.procoach.athlete.domain.Sex;
import com.fitness.procoach.coach.domain.Coach;
import com.fitness.procoach.coach.domain.CoachRepository;
import com.fitness.procoach.security.application.AuthService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * T-104/US-043: API de leitura do painel admin — autorização, contrato da
 * lista/detalhe/atletas, busca/filtros, 404 e arquivamento.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminCoachControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	@Autowired
	private CoachRepository coachRepository;

	@Autowired
	private AthleteApplicationService athleteService;

	private static String unique(String prefix) {
		return prefix + "-" + UUID.randomUUID();
	}

	private static String bearer(String token) {
		return "Bearer " + token;
	}

	private String adminToken() {
		return authService.login("admin", "procoach").tokens().accessToken();
	}

	private Coach registerCoach(String name) {
		String email = unique("coach-t104") + "@test.com";
		AuthService.CoachRegistration registration = authService.registerCoach(name, email, "senha123!");
		return coachRepository.findByUserId(registration.userId()).orElseThrow();
	}

	private com.fitness.procoach.athlete.domain.Athlete registerAthlete(Coach coach, String name) {
		return athleteService.register(new RegisterAthleteCommand(coach.userId(), name, Sex.MALE,
				LocalDate.of(1995, 1, 1), new BigDecimal("175.0"), new BigDecimal("70.0"),
				Goal.HYPERTROPHY, null));
	}

	private void changeStatus(Coach coach, com.fitness.procoach.athlete.domain.Athlete athlete,
			com.fitness.procoach.athlete.domain.AthleteStatus status) {
		athleteService.changeStatus(new AthleteApplicationService.ChangeStatusCommand(coach.userId(),
				athlete.id().value(), status, "ajuste de teste"));
	}

	@Test
	void coachAndAthleteReceive403WhileAdminReceives200() throws Exception {
		Coach coach = registerCoach(unique("Coach Auth"));
		String coachToken = authService.registerCoach("Coach Token", unique("coach-token") + "@test.com",
				"senha123!").tokens().accessToken();

		mockMvc.perform(get("/api/v1/admin/summary").header("Authorization", bearer(coachToken)))
				.andExpect(status().isForbidden());

		com.fitness.procoach.athlete.domain.Athlete athlete = registerAthlete(coach, "Atleta Autorizado");
		String athleteToken = authService.registerAthleteCredential(unique("atleta-token") + "@test.com",
				"senha123!", athlete.id().value()).tokens().accessToken();
		mockMvc.perform(get("/api/v1/admin/coaches").header("Authorization", bearer(athleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/admin/summary").header("Authorization", bearer(adminToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalCoaches").isNumber())
				.andExpect(jsonPath("$.adminCount").isNumber());
	}

	@Test
	void listReturnsCoachIdentityStatusAccessAndAthleteCountsWithSearch() throws Exception {
		String name = unique("Coach Lista T104");
		Coach coach = registerCoach(name);
		registerAthlete(coach, "Atleta Ativo");
		com.fitness.procoach.athlete.domain.Athlete paused = registerAthlete(coach, "Atleta Pausado");
		changeStatus(coach, paused, com.fitness.procoach.athlete.domain.AthleteStatus.PAUSED);

		mockMvc.perform(get("/api/v1/admin/coaches")
						.param("search", name)
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(1))
				.andExpect(jsonPath("$.items[0].coachId").value(coach.id().value().toString()))
				.andExpect(jsonPath("$.items[0].name").value(name))
				.andExpect(jsonPath("$.items[0].email").isNotEmpty())
				.andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
				.andExpect(jsonPath("$.items[0].accessStatus").value("ACTIVE"))
				.andExpect(jsonPath("$.items[0].athleteCount").value(2))
				.andExpect(jsonPath("$.items[0].activeAthleteCount").value(1))
				.andExpect(jsonPath("$.items[0].createdAt").exists());
	}

	@Test
	void detailReturnsCountsAndAthletesWithoutClinicalContent() throws Exception {
		Coach coach = registerCoach(unique("Coach Detalhe"));
		com.fitness.procoach.athlete.domain.Athlete active = registerAthlete(coach, "Atleta Com Acesso");
		com.fitness.procoach.athlete.domain.Athlete paused = registerAthlete(coach, "Atleta Pausado");
		com.fitness.procoach.athlete.domain.Athlete finished = registerAthlete(coach, "Atleta Finalizado");
		changeStatus(coach, paused, com.fitness.procoach.athlete.domain.AthleteStatus.PAUSED);
		changeStatus(coach, finished, com.fitness.procoach.athlete.domain.AthleteStatus.FINISHED);
		authService.registerAthleteCredential(unique("atleta-acesso") + "@test.com", "senha123!",
				active.id().value());

		mockMvc.perform(get("/api/v1/admin/coaches/{coachId}", coach.id().value())
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.athleteCount").value(3))
				.andExpect(jsonPath("$.activeAthleteCount").value(1))
				.andExpect(jsonPath("$.pausedAthleteCount").value(1))
				.andExpect(jsonPath("$.finishedAthleteCount").value(1))
				.andExpect(jsonPath("$.accessStatus").value("ACTIVE"));

		mockMvc.perform(get("/api/v1/admin/coaches/{coachId}/athletes", coach.id().value())
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].athleteId").exists())
				.andExpect(jsonPath("$[0].name").exists())
				.andExpect(jsonPath("$[0].status").exists())
				.andExpect(jsonPath("$[0].goal").exists())
				.andExpect(jsonPath("$[0].accessStatus").exists())
				.andExpect(jsonPath("$[0].createdAt").exists())
				.andExpect(jsonPath("$[0].diet").doesNotExist())
				.andExpect(jsonPath("$[0].training").doesNotExist())
				.andExpect(jsonPath("$[0].assessment").doesNotExist());

		mockMvc.perform(get("/api/v1/admin/coaches/{coachId}/athletes", coach.id().value())
						.param("status", "PAUSED")
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].status").value("PAUSED"));
	}

	@Test
	void archivedCoachIsHiddenByDefaultAndDetailReturns404() throws Exception {
		String name = unique("Coach Arquivado");
		Coach coach = registerCoach(name);
		coach.cancel();
		coachRepository.save(coach);

		mockMvc.perform(get("/api/v1/admin/coaches")
						.param("search", name)
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(0));

		mockMvc.perform(get("/api/v1/admin/coaches")
						.param("search", name)
						.param("includeArchived", "true")
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(1))
				.andExpect(jsonPath("$.items[0].status").value("CANCELLED"))
				.andExpect(jsonPath("$.items[0].accessStatus").value("DISABLED"));

		mockMvc.perform(get("/api/v1/admin/coaches/{coachId}", coach.id().value())
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("COACH_NOT_FOUND"));

		mockMvc.perform(get("/api/v1/admin/coaches/{coachId}", UUID.randomUUID())
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("COACH_NOT_FOUND"));
	}

}
