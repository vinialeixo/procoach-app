package com.fitness.procoach.security;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerAthlete;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.application.AuthTokens;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Suíte abrangente de segurança, RBAC e isolamento multi-tenant (Issue #70 / T-012).
 *
 * <p>Cobre, com tokens JWT reais (nunca {@code @WithMockUser}):
 * <ol>
 *   <li>Autenticação obrigatória ({@code 401}) e rejeição de refresh token como Bearer;</li>
 *   <li>Isolamento multi-tenant entre coaches (Coach B não lê nem altera recursos de Coach A
 *       em athlete, assessment, diet/meals/supplements/warnings, foods, library, training e invites);</li>
 *   <li>Isolamento de dados do atleta (Atleta A acessa apenas os próprios dados, recebe {@code 403}/{@code 404}
 *       nos dados do Atleta B, e atleta FINALIZED perde acesso em todos os endpoints protegidos);</li>
 *   <li>Matriz de {@code @PreAuthorize} entre {@code ROLE_COACH}, {@code ROLE_ATHLETE} e {@code ROLE_ADMIN}
 *       em todos os controllers do backend (usando payloads válidos para exercitar efetivamente {@code @PreAuthorize}
 *       após {@code @Valid}).</li>
 * </ol>
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RbacAndTenantIsolationSecurityTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	private String adminToken;

	private String coachAToken;
	private String coachARefreshToken;
	private String athleteAId;
	private String athleteAToken;

	private String coachBToken;
	private String athleteBId;
	private String athleteBToken;

	private String finishedAthleteId;
	private String finishedAthleteToken;

	// Recursos de Coach A (para testes cross-tenant de Coach B e de RBAC)
	private String assessmentA1Id;
	private String assessmentA2Id;
	private String dietAApprovedId;
	private String dietADraftId;
	private String mealAId;
	private String mealItemAId;
	private String customFoodAId;
	private String customFoodAName;
	private String exerciseAId;
	private String exerciseAName;
	private String periodizationAId;
	private String planAId;
	private String trainingAId;
	private String prescriptionAId;
	private String activityBlockAId;
	private String inviteAId;
	private String athleteUninvitedOfAId;

	// Recursos de Coach B / Atleta B (para testes de isolamento Atleta A -> Atleta B)
	private String notificationBId;

	@BeforeAll
	void setUpFixtures() throws Exception {
		adminToken = authService.login("admin", "procoach").tokens().accessToken();

		AuthTokens coachATokens = authService.registerCoach("Coach Alpha", uniqueEmail("rbac-coach-a"), "senha123!")
				.tokens();
		coachAToken = coachATokens.accessToken();
		coachARefreshToken = coachATokens.refreshToken();
		athleteAId = registerAthlete(mockMvc, coachAToken);
		athleteAToken = authService.registerAthleteCredential(uniqueEmail("rbac-athlete-a"), "senha123!",
				UUID.fromString(athleteAId)).tokens().accessToken();

		// Atleta extra do Coach A sem credencial para testar convites pendentes
		athleteUninvitedOfAId = registerAthlete(mockMvc, coachAToken);
		mockMvc.perform(post("/api/v1/auth/invites")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "email": "%s"}
								""".formatted(athleteUninvitedOfAId, uniqueEmail("rbac-invite-a"))))
				.andExpect(status().isCreated());
		MvcResult invitesResult = mockMvc.perform(get("/api/v1/athletes/{athleteId}/invites", athleteUninvitedOfAId)
						.header("Authorization", bearer(coachAToken)))
				.andExpect(status().isOk())
				.andReturn();
		inviteAId = JsonPath.read(invitesResult.getResponse().getContentAsString(), "$[0].id");

		// Coach B + Atleta B
		coachBToken = registerCoach(mockMvc, uniqueEmail("rbac-coach-b"));
		athleteBId = registerAthlete(mockMvc, coachBToken);
		athleteBToken = authService.registerAthleteCredential(uniqueEmail("rbac-athlete-b"), "senha123!",
				UUID.fromString(athleteBId)).tokens().accessToken();

		// Atleta finalizado (acesso revogado)
		finishedAthleteId = registerAthlete(mockMvc, coachAToken);
		finishedAthleteToken = authService.registerAthleteCredential(uniqueEmail("rbac-athlete-finished"), "senha123!",
				UUID.fromString(finishedAthleteId)).tokens().accessToken();
		mockMvc.perform(post("/api/v1/athletes/{id}/status", finishedAthleteId)
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"status": "FINISHED", "reason": "Encerramento de acompanhamento"}
								"""))
				.andExpect(status().isOk());

		// Avaliações do Atleta A (2 registros para permitir /compare)
		assessmentA1Id = createAssessment(coachAToken, athleteAId, "2026-08-01", 80.0);
		assessmentA2Id = createAssessment(coachAToken, athleteAId, "2026-09-01", 78.5);

		// Dietas do Atleta A: v1 aprovada (visível ao atleta) + v2 em DRAFT (com refeição, item e suplemento)
		dietAApprovedId = createDiet(coachAToken, athleteAId, 2400);
		approveDiet(coachAToken, dietAApprovedId);

		MvcResult dietV2 = mockMvc.perform(post("/api/v1/diets/{id}/versions", dietAApprovedId)
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "objective": "CUTTING",
								  "calories": 2200,
								  "protein": 170,
								  "carbohydrates": 220,
								  "fat": 60,
								  "changeReason": "Ajuste semanal de calorias"
								}
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		dietADraftId = JsonPath.read(dietV2.getResponse().getContentAsString(), "$.id");

		MvcResult mealResult = mockMvc.perform(post("/api/v1/diets/{id}/meals", dietADraftId)
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Café da manhã", "order": 1, "time": "07:00", "notes": "Refeição 1"}
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		mealAId = JsonPath.read(mealResult.getResponse().getContentAsString(), "$.meals[0].id");

		MvcResult itemResult = mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietADraftId, mealAId)
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Aveia em flocos",
								  "source": "CUSTOM",
								  "kind": "FOOD",
								  "state": "RAW",
								  "quantityG": 60.0,
								  "calories": 220.0,
								  "protein": 8.0,
								  "carbohydrates": 38.0,
								  "fat": 4.0
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		mealItemAId = JsonPath.read(itemResult.getResponse().getContentAsString(), "$.meals[0].items[0].id");

		mockMvc.perform(post("/api/v1/diets/{id}/supplements", dietADraftId)
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Creatina", "dose": "5 g", "timing": "Pós-treino", "countsTowardMacros": false}
								"""))
				.andExpect(status().isCreated());

		// Dieta aprovada para Atleta B (gera notificação in-app para Atleta B)
		String dietBId = createDiet(coachBToken, athleteBId, 2300);
		approveDiet(coachBToken, dietBId);
		MvcResult notifBResult = mockMvc.perform(get("/api/v1/notifications")
						.param("athleteId", athleteBId)
						.header("Authorization", bearer(athleteBToken)))
				.andExpect(status().isOk())
				.andReturn();
		notificationBId = JsonPath.read(notifBResult.getResponse().getContentAsString(), "$[0].id");

		// Alimento CUSTOM do Coach A
		customFoodAName = "AlimentoCustomCoachA-" + UUID.randomUUID();
		MvcResult foodResult = mockMvc.perform(post("/api/v1/foods")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "%s",
								  "category": "Suplementos",
								  "calories": 380.0,
								  "protein": 80.0,
								  "carbohydrates": 5.0,
								  "fat": 4.0,
								  "stateDefault": "AS_SERVED"
								}
								""".formatted(customFoodAName)))
				.andExpect(status().isCreated())
				.andReturn();
		customFoodAId = JsonPath.read(foodResult.getResponse().getContentAsString(), "$.id");

		// Exercício da biblioteca do Coach A
		exerciseAName = "ExercicioExclusivoCoachA-" + UUID.randomUUID();
		MvcResult exerciseResult = mockMvc.perform(post("/api/v1/library/exercises")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "%s",
								  "muscleGroups": ["PEITO", "TRICEPS"],
								  "equipment": "BARRA_LIVRE",
								  "execution": "Descer a barra controlada até o peito e empurrar.",
								  "commonErrors": [],
								  "progressions": [],
								  "regressions": [],
								  "contraindications": [],
								  "references": []
								}
								""".formatted(exerciseAName)))
				.andExpect(status().isCreated())
				.andReturn();
		exerciseAId = JsonPath.read(exerciseResult.getResponse().getContentAsString(), "$.id");

		// Periodização, plano, treino, prescrição e bloco de atividade do Coach A (ativos para visão do Atleta A)
		MvcResult perResult = mockMvc.perform(post("/api/v1/training/periodizations")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "name": "Macrociclo RBAC",
								  "description": "Bloco de testes",
								  "startDate": "2026-09-07",
								  "endDate": "2026-11-29"
								}
								""".formatted(athleteAId)))
				.andExpect(status().isCreated())
				.andReturn();
		periodizationAId = JsonPath.read(perResult.getResponse().getContentAsString(), "$.id");

		MvcResult planResult = mockMvc.perform(post("/api/v1/training/plans")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "periodizationId": "%s",
								  "name": "Plano RBAC",
								  "description": "Plano de hipertrofia"
								}
								""".formatted(athleteAId, periodizationAId)))
				.andExpect(status().isCreated())
				.andReturn();
		planAId = JsonPath.read(planResult.getResponse().getContentAsString(), "$.id");

		MvcResult trainingResult = mockMvc.perform(post("/api/v1/training/trainings")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "periodizationId": "%s",
								  "planId": "%s",
								  "athleteId": "%s",
								  "name": "Treino A",
								  "description": "Peito e tríceps",
								  "weekNumber": 1,
								  "dayOfWeek": 1
								}
								""".formatted(periodizationAId, planAId, athleteAId)))
				.andExpect(status().isCreated())
				.andReturn();
		trainingAId = JsonPath.read(trainingResult.getResponse().getContentAsString(), "$.id");

		MvcResult prescResult = mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingAId)
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "exerciseName": "Supino reto",
								  "customExercise": true,
								  "orderIndex": 1,
								  "sets": 4,
								  "repetitions": 10,
								  "load": 60.0,
								  "intensityType": "RPE",
								  "intensityValue": 8.0,
								  "restSeconds": 90
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		prescriptionAId = JsonPath.read(prescResult.getResponse().getContentAsString(), "$.exercises[0].id");

		MvcResult blockResult = mockMvc.perform(post("/api/v1/training/trainings/{id}/activity-blocks", trainingAId)
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "type": "CARDIO",
								  "description": "Esteira inclinada",
								  "durationMinutes": 20,
								  "met": 6.0,
								  "orderIndex": 0
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		activityBlockAId = JsonPath.read(blockResult.getResponse().getContentAsString(), "$.activityBlocks[0].id");

		// Publicar o plano promove automaticamente o plano e suas sessões para ACTIVE
		activateTrainingResource(coachAToken, "/api/v1/training/plans", planAId);
	}

	// ---- Helpers de setup ----

	private String createAssessment(String token, String athleteId, String date, double weightKg) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/assessments")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "assessmentDate": "%s",
								  "weightKg": %s,
								  "heightCm": 175.0
								}
								""".formatted(athleteId, date, weightKg)))
				.andExpect(status().isCreated())
				.andReturn();
		return JsonPath.read(res.getResponse().getContentAsString(), "$.id");
	}

	private String createDiet(String token, String athleteId, int calories) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "objective": "CUTTING",
								  "calories": %d,
								  "protein": 170,
								  "carbohydrates": 250,
								  "fat": 65
								}
								""".formatted(athleteId, calories)))
				.andExpect(status().isCreated())
				.andReturn();
		return JsonPath.read(res.getResponse().getContentAsString(), "$.id");
	}

	private void approveDiet(String token, String dietId) throws Exception {
		for (String target : new String[] { "IN_REVIEW", "APPROVED" }) {
			mockMvc.perform(post("/api/v1/diets/{id}/status", dietId)
							.header("Authorization", bearer(token))
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"status": "%s"}
									""".formatted(target)))
					.andExpect(status().isOk());
		}
	}

	private void activateTrainingResource(String token, String basePath, String id) throws Exception {
		for (String target : new String[] { "IN_REVIEW", "ACTIVE" }) {
			mockMvc.perform(post(basePath + "/{id}/transition", id)
							.header("Authorization", bearer(token))
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"targetStatus": "%s"}
									""".formatted(target)))
					.andExpect(status().isOk());
		}
	}

	// =========================================================================
	// 1. Autenticação obrigatória (401) e rejeição de tokens inválidos / refresh
	// =========================================================================

	@Test
	@DisplayName("1.1 Requisições sem Bearer retornam 401 em todos os módulos")
	void requisicoesSemBearerRetornam401EmTodosOsModulos() throws Exception {
		mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/athletes")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/assessments").param("athleteId", athleteAId)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteAId)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/foods")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/library/exercises")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/training/periodizations/athlete/{id}", athleteAId))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteAId))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteAId))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/notifications").param("athleteId", athleteAId))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/admin/summary")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/admin/admins")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("1.2 Token inválido ou refresh token usado como Bearer retorna 401")
	void tokenInvalidoOuRefreshTokenComoBearerRetorna401() throws Exception {
		mockMvc.perform(get("/api/v1/athletes")
						.header("Authorization", "Bearer token-invalido.jwt.assinatura"))
				.andExpect(status().isUnauthorized());

		// Refresh token NÃO pode autenticar endpoints protegidos (validator type=access)
		mockMvc.perform(get("/api/v1/athletes")
						.header("Authorization", bearer(coachARefreshToken)))
				.andExpect(status().isUnauthorized());
	}

	// =========================================================================
	// 2. Isolamento multi-tenant entre Coaches (Coach B vs recursos de Coach A)
	// =========================================================================

	@Test
	@DisplayName("2.1 Coach B não acessa, lista nem altera atleta (nem histórico/protocolos) do Coach A")
	void coachBNaoAcessaNemAlteraAtletaDoCoachA() throws Exception {
		// Listagem só retorna carteira própria
		mockMvc.perform(get("/api/v1/athletes").header("Authorization", bearer(coachBToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].id", hasItem(athleteBId)))
				.andExpect(jsonPath("$[*].id", not(hasItem(athleteAId))));

		// Anti-IDOR por {id}: 404 uniforme (não vaza existência)
		mockMvc.perform(get("/api/v1/athletes/{id}", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(patch("/api/v1/athletes/{id}", athleteAId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Alterado por Coach B"}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/athletes/{id}/protocols", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/athletes/{id}/status", athleteAId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"status": "PAUSED", "reason": "Tentativa indevida"}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/v1/athletes/{id}", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("2.2 Coach B não acessa, compara nem registra avaliações de atleta do Coach A")
	void coachBNaoAcessaNemRegistraAvaliacoesDeAtletaDoCoachA() throws Exception {
		mockMvc.perform(post("/api/v1/assessments")
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "assessmentDate": "2026-10-01", "weightKg": 79.0, "heightCm": 175.0}
								""".formatted(athleteAId)))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/assessments/{id}", assessmentA1Id)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		// Endpoints com @PreAuthorize("@athleteGuard.canAccess(authentication, #athleteId)") retornam 403
		mockMvc.perform(get("/api/v1/assessments")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/assessments/compare")
						.param("athleteId", athleteAId)
						.param("from", assessmentA1Id)
						.param("to", assessmentA2Id)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("2.3 Coach B não acessa nem altera dietas, refeições, itens, suplementos ou warnings do Coach A")
	void coachBNaoAcessaNemAlteraDietasRefeicoesSuplementosOuWarningsDoCoachA() throws Exception {
		// Leitura por athleteId -> 403 (@athleteGuard)
		mockMvc.perform(get("/api/v1/diets")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/diets/history")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/diets/energy-balance")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());

		// Leitura e mutação por {id} -> 404 anti-IDOR
		mockMvc.perform(get("/api/v1/diets/{id}", dietADraftId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/diets/{id}/energy-balance", dietADraftId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/diets/{id}/versions", dietADraftId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "objective": "CUTTING", "calories": 2000, "protein": 160,
								  "carbohydrates": 200, "fat": 60, "changeReason": "Tentativa B"
								}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/diets/{id}/status", dietADraftId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"status": "IN_REVIEW"}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/diets/{id}/meals", dietADraftId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Lanche indevido", "order": 2}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietADraftId, mealAId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Banana", "source": "CUSTOM", "kind": "FOOD", "state": "RAW",
								  "quantityG": 100.0, "calories": 89.0, "protein": 1.1, "carbohydrates": 22.8, "fat": 0.3
								}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietADraftId, mealAId, mealItemAId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"quantityG": 90.0, "calories": 330.0, "protein": 12.0, "carbohydrates": 57.0, "fat": 6.0}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/duplicate", dietADraftId, mealAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietADraftId, mealAId, mealItemAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}", dietADraftId, mealAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/diets/{id}/supplements", dietADraftId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Ômega 3", "dose": "2 g", "countsTowardMacros": false}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/v1/diets/{id}/supplements/{name}", dietADraftId, "Creatina")
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/diets/warnings")
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "calories": 2000, "protein": 150, "carbohydrates": 200, "fat": 60}
								""".formatted(athleteAId)))
				.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("2.4 Coach B não acessa alimentos CUSTOM nem exercícios da biblioteca do Coach A")
	void coachBNaoAcessaAlimentosCustomOuExerciciosDaBibliotecaDoCoachA() throws Exception {
		// Catálogo de alimentos CUSTOM
		mockMvc.perform(get("/api/v1/foods/{id}", customFoodAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/foods")
						.param("query", customFoodAName)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isEmpty());

		// Biblioteca de exercícios
		mockMvc.perform(get("/api/v1/library/exercises/{id}", exerciseAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/library/exercises")
						.param("name", exerciseAName)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isEmpty());

		mockMvc.perform(put("/api/v1/library/exercises/{id}", exerciseAId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Editado por B",
								  "muscleGroups": ["PEITO"],
								  "equipment": "BARRA_LIVRE",
								  "execution": "Execução alterada",
								  "commonErrors": [],
								  "progressions": [],
								  "regressions": [],
								  "contraindications": [],
								  "references": []
								}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/v1/library/exercises/{id}", exerciseAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("2.5 Coach B não acessa nem altera periodização, schedule, volume, prescrições ou blocos do Coach A")
	void coachBNaoAcessaNemAlteraTreinosScheduleVolumePrescricoesOuBlocosDoCoachA() throws Exception {
		// Endpoints por athleteId -> 403 (@athleteGuard)
		mockMvc.perform(get("/api/v1/training/periodizations/athlete/{id}", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}/latest", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isForbidden());

		// Endpoints de schedule, generate-weeks, weekly-volume, prescrições e blocos -> 404 anti-IDOR
		mockMvc.perform(put("/api/v1/training/periodizations/{id}/schedule", periodizationAId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"microcycles": [{"weekNumber": 1, "type": "BASE"}]}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/training/plans/{id}/generate-weeks", planAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/training/plans/{id}/weekly-volume", planAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/{prescriptionId}", trainingAId, prescriptionAId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "exerciseName": "Supino reto",
								  "sets": 5,
								  "repetitions": 8,
								  "load": 70.0,
								  "intensityType": "RPE",
								  "intensityValue": 8.5,
								  "restSeconds": 120
								}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/v1/training/trainings/{id}/exercises/{prescriptionId}", trainingAId, prescriptionAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/training/trainings/{id}/activity-blocks", trainingAId)
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"type": "CARDIO", "description": "Bike", "durationMinutes": 15}
								"""))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/v1/training/trainings/{id}/activity-blocks/{blockId}", trainingAId, activityBlockAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("2.6 Coach B não gera, lista, revoga nem reenvia convites de atleta do Coach A")
	void coachBNaoGerenciaConvitesDeAtletaDoCoachA() throws Exception {
		mockMvc.perform(post("/api/v1/auth/invites")
						.header("Authorization", bearer(coachBToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "email": "%s"}
								""".formatted(athleteUninvitedOfAId, uniqueEmail("hijack-invite"))))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/athletes/{athleteId}/invites", athleteUninvitedOfAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/athletes/{athleteId}/invites/{inviteId}/revoke", athleteUninvitedOfAId, inviteAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/v1/athletes/{athleteId}/invites/resend", athleteUninvitedOfAId)
						.header("Authorization", bearer(coachBToken)))
				.andExpect(status().isNotFound());
	}

	// =========================================================================
	// 3. Isolamento de dados do Atleta (Atleta A só acessa próprios dados)
	// =========================================================================

	@Test
	@DisplayName("3.1 Atleta A acessa os próprios dados em todos os endpoints de leitura autorizados")
	void atletaAAcessaOsPropriosDadosEmTodosOsEndpointsDeLeitura() throws Exception {
		mockMvc.perform(get("/api/v1/assessments")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));

		mockMvc.perform(get("/api/v1/assessments/compare")
						.param("athleteId", athleteAId)
						.param("from", assessmentA1Id)
						.param("to", assessmentA2Id)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/v1/diets")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(dietAApprovedId));

		mockMvc.perform(get("/api/v1/diets/history")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].id", hasItem(dietAApprovedId)))
				.andExpect(jsonPath("$[*].id", not(hasItem(dietADraftId))));

		mockMvc.perform(get("/api/v1/diets/energy-balance")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/v1/training/periodizations/athlete/{id}", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isArray());

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}/latest", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(planAId));

		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		mockMvc.perform(get("/api/v1/notifications")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isOk());
	}

	@Test
	@DisplayName("3.2 Atleta A não acessa dados do Atleta B em nenhum módulo (403/404)")
	void atletaANaoAcessaDadosDoAtletaBEmNenhumModulo() throws Exception {
		mockMvc.perform(get("/api/v1/assessments")
						.param("athleteId", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/assessments/compare")
						.param("athleteId", athleteBId)
						.param("from", assessmentA1Id)
						.param("to", assessmentA2Id)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/diets")
						.param("athleteId", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/diets/history")
						.param("athleteId", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/diets/energy-balance")
						.param("athleteId", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/periodizations/athlete/{id}", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}/latest", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/notifications")
						.param("athleteId", athleteBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		// Atleta A não consegue marcar como lida uma notificação do Atleta B -> 404 anti-IDOR
		mockMvc.perform(post("/api/v1/notifications/{id}/read", notificationBId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("3.3 Atleta com status FINISHED perde acesso aos próprios dados (403)")
	void atletaComStatusFinalizadoPerdeAcessoAosPropriosDados() throws Exception {
		mockMvc.perform(get("/api/v1/assessments")
						.param("athleteId", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/diets")
						.param("athleteId", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/diets/history")
						.param("athleteId", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/diets/energy-balance")
						.param("athleteId", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/periodizations/athlete/{id}", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}/latest", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/notifications")
						.param("athleteId", finishedAthleteId)
						.header("Authorization", bearer(finishedAthleteToken)))
				.andExpect(status().isForbidden());
	}

	// =========================================================================
	// 4. Matriz @PreAuthorize: ROLE_ATHLETE vs ROLE_COACH vs ROLE_ADMIN
	// =========================================================================

	@Test
	@DisplayName("4.1 ROLE_ATHLETE recebe 403 em todos os endpoints protegidos por hasRole('COACH') ou hasRole('ADMIN')")
	void atletaRecebe403EmEndpointsExclusivosDeCoachEAdmin() throws Exception {
		// AthleteController (todos os 8 endpoints)
		mockMvc.perform(post("/api/v1/athletes")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Atleta Novo", "sex": "MALE", "birthDate": "1998-01-01",
								 "height": 175.0, "weight": 72.0, "goal": "HYPERTROPHY"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/athletes").header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/athletes/{id}", athleteAId).header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/v1/athletes/{id}", athleteAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Nome Editado"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/athletes/{id}/protocols", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/athletes/{id}/status", athleteAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"status": "PAUSED", "reason": "Tentativa"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/athletes/{id}", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		// AssessmentController (coach-only)
		mockMvc.perform(post("/api/v1/assessments")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "assessmentDate": "2026-10-10", "weightKg": 78.0, "heightCm": 175.0}
								""".formatted(athleteAId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/assessments/{id}", assessmentA1Id)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		// DietController (coach-only)
		mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "objective": "CUTTING", "calories": 2000, "protein": 150,
								 "carbohydrates": 200, "fat": 60}
								""".formatted(athleteAId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/diets/{id}", dietAApprovedId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/diets/{id}/energy-balance", dietAApprovedId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/{id}/versions", dietADraftId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"objective": "CUTTING", "calories": 2000, "protein": 150,
								 "carbohydrates": 200, "fat": 60, "changeReason": "Teste"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/{id}/status", dietADraftId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"status": "IN_REVIEW"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/{id}/meals", dietADraftId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Lanche", "order": 2}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietADraftId, mealAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Banana", "source": "CUSTOM", "kind": "FOOD", "state": "RAW",
								 "quantityG": 100.0, "calories": 89.0, "protein": 1.1, "carbohydrates": 22.8, "fat": 0.3}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietADraftId, mealAId, mealItemAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"quantityG": 80.0, "calories": 290.0, "protein": 10.0, "carbohydrates": 50.0, "fat": 5.0}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/duplicate", dietADraftId, mealAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietADraftId, mealAId, mealItemAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}", dietADraftId, mealAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/warnings")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "calories": 2000, "protein": 150, "carbohydrates": 200, "fat": 60}
								""".formatted(athleteAId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/{id}/supplements", dietADraftId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Ômega 3", "dose": "2 g", "countsTowardMacros": false}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/diets/{id}/supplements/{name}", dietADraftId, "Creatina")
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		// FoodController (coach-only)
		mockMvc.perform(get("/api/v1/foods").header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/foods/{id}", customFoodAId).header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/foods")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Alimento Atleta", "category": "Outros", "calories": 100.0,
								 "protein": 10.0, "carbohydrates": 10.0, "fat": 2.0, "stateDefault": "RAW"}
								"""))
				.andExpect(status().isForbidden());

		// ExerciseController (coach-only)
		mockMvc.perform(get("/api/v1/library/exercises").header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/library/exercises/{id}", exerciseAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/library/exercises")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Flexão", "muscleGroups": ["PEITO"], "equipment": "PESO_CORPORAL",
								 "execution": "Apoiar mãos no chão", "commonErrors": [], "progressions": [],
								 "regressions": [], "contraindications": [], "references": []}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/library/exercises/{id}", exerciseAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Flexão", "muscleGroups": ["PEITO"], "equipment": "PESO_CORPORAL",
								 "execution": "Apoiar mãos no chão", "commonErrors": [], "progressions": [],
								 "regressions": [], "contraindications": [], "references": []}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/library/exercises/{id}", exerciseAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		// Training controllers (coach-only)
		mockMvc.perform(post("/api/v1/training/periodizations")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "name": "Macro", "description": "Desc",
								 "startDate": "2026-09-07", "endDate": "2026-11-29"}
								""".formatted(athleteAId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/training/periodizations/{id}", periodizationAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/training/periodizations/{id}/schedule", periodizationAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"microcycles": [{"weekNumber": 1, "type": "BASE"}]}
								"""))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/v1/training/plans")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "periodizationId": "%s", "name": "Plano", "description": "Desc"}
								""".formatted(athleteAId, periodizationAId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/training/plans/{id}", planAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/training/plans/{id}/versions", planAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"newName": "Plano v2", "newDescription": "Desc"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/training/plans/{id}/transition", planAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"targetStatus": "FINISHED"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/training/plans/{id}", planAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/training/plans/{id}/generate-weeks", planAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/training/plans/{id}/weekly-volume", planAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/v1/training/trainings")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"periodizationId": "%s", "planId": "%s", "athleteId": "%s",
								 "name": "Treino B", "description": "Costas", "weekNumber": 1, "dayOfWeek": 2}
								""".formatted(periodizationAId, planAId, athleteAId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/training/trainings/{id}", trainingAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/training/trainings/periodization/{id}", periodizationAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"exerciseName": "Remada", "customExercise": true, "orderIndex": 2,
								 "sets": 3, "repetitions": 12, "load": 40.0, "intensityType": "RPE",
								 "intensityValue": 7.5, "restSeconds": 60}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/reorder", trainingAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"orderedPrescriptionIds": ["%s"]}
								""".formatted(prescriptionAId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/{pId}", trainingAId, prescriptionAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"exerciseName": "Supino", "sets": 4, "repetitions": 10, "load": 60.0,
								 "intensityType": "RPE", "intensityValue": 8.0, "restSeconds": 90}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/training/trainings/{id}/exercises/{pId}", trainingAId, prescriptionAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/training/trainings/{id}/activity-blocks", trainingAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"type": "CARDIO", "description": "Corrida", "durationMinutes": 20}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/training/trainings/{id}/activity-blocks/{bId}", trainingAId, activityBlockAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/training/trainings/{id}/transition", trainingAId)
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"targetStatus": "FINISHED"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/training/trainings/{id}", trainingAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		// Invites (coach-only)
		mockMvc.perform(post("/api/v1/auth/invites")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"athleteId": "%s", "email": "convite@test.com"}
								""".formatted(athleteAId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/athletes/{id}/invites", athleteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/athletes/{id}/invites/{inviteId}/revoke", athleteUninvitedOfAId, inviteAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/athletes/{id}/invites/resend", athleteUninvitedOfAId)
						.header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());

		// Admin (admin-only — bloqueado já no SecurityFilterChain /api/v1/admin/**)
		mockMvc.perform(get("/api/v1/admin/summary").header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/admin/coaches").header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/admin/admins").header("Authorization", bearer(athleteAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/admin/me/password")
						.header("Authorization", bearer(athleteAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"currentPassword": "a", "newPassword": "NovaSenha@123"}
								"""))
				.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("4.2 ROLE_COACH recebe 403 em todos os endpoints exclusivos de ATHLETE e ADMIN")
	void coachRecebe403EmEndpointsExclusivosDeAtletaEAdmin() throws Exception {
		// NotificationController (athlete-only — todos os 7 endpoints)
		mockMvc.perform(get("/api/v1/notifications")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(coachAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/notifications/{id}/read", notificationBId)
						.header("Authorization", bearer(coachAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/notifications/read-all")
						.header("Authorization", bearer(coachAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/notifications/preferences")
						.header("Authorization", bearer(coachAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/notifications/preferences")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"emailEnabled": false, "pushEnabled": false}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/notifications/devices")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token": "fcm-token-coach", "platform": "WEB"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/notifications/devices")
						.param("token", "fcm-token-coach")
						.header("Authorization", bearer(coachAToken)))
				.andExpect(status().isForbidden());

		// AdminCoachController & AdminAccountController (admin-only)
		mockMvc.perform(get("/api/v1/admin/summary").header("Authorization", bearer(coachAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/admin/coaches").header("Authorization", bearer(coachAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Novo Coach", "email": "novo@test.com"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/admin/admins").header("Authorization", bearer(coachAToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"username": "admin2", "email": "admin2@test.com", "password": "SenhaForte@123"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/admin/me/password")
						.header("Authorization", bearer(coachAToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"currentPassword": "a", "newPassword": "NovaSenha@123"}
								"""))
				.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("4.3 ROLE_ADMIN recebe 403 em endpoints clínicos, de coach e de atleta")
	void adminRecebe403EmEndpointsClinicosDeCoachEDeAtleta() throws Exception {
		// Athlete
		mockMvc.perform(get("/api/v1/athletes").header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/athletes/{id}", athleteAId).header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteAId).header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/athletes/{id}/protocols", athleteAId).header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());

		// Assessment
		mockMvc.perform(get("/api/v1/assessments/{id}", assessmentA1Id).header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/assessments")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/assessments/compare")
						.param("athleteId", athleteAId)
						.param("from", assessmentA1Id)
						.param("to", assessmentA2Id)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());

		// Diet & Foods
		mockMvc.perform(get("/api/v1/diets/{id}", dietAApprovedId).header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/diets")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/diets/history")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/diets/energy-balance")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/foods").header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());

		// Library
		mockMvc.perform(get("/api/v1/library/exercises").header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());

		// Training
		mockMvc.perform(get("/api/v1/training/periodizations/athlete/{id}", athleteAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());

		// Notifications
		mockMvc.perform(get("/api/v1/notifications")
						.param("athleteId", athleteAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/notifications/preferences")
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());

		// Invites
		mockMvc.perform(get("/api/v1/athletes/{id}/invites", athleteUninvitedOfAId)
						.header("Authorization", bearer(adminToken)))
				.andExpect(status().isForbidden());
	}
}
