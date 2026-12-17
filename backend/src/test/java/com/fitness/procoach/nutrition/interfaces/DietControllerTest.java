package com.fitness.procoach.nutrition.interfaces;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerAthlete;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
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
 * Testes de integração dos endpoints de dieta (US-007, T-058): POST de criação
 * da primeira versão (201 + Location + DTO), validação (400), GET da versão
 * mais recente / histórico e autorização — um coach não grava/lê dieta de
 * atleta de outro coach.
 *
 * <p>Usa token JWT real (nunca {@code @WithMockUser}) para exercitar a
 * resolução server-side do coachId a partir do subject do JWT.</p>
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DietControllerTest {

	@Autowired
	private MockMvc mockMvc;

	private String validRequestJson(String athleteId) {
		return """
				{
				  "athleteId": "%s",
				  "objective": "HYPERTROPHY",
				  "calories": 2500,
				  "protein": 180,
				  "carbohydrates": 250,
				  "fat": 80
				}
				""".formatted(athleteId);
	}

	@Test
	void criaPrimeiraVersaoComSucesso() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coachToken);

		mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequestJson(athleteId)))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location",
						org.hamcrest.Matchers.matchesRegex(".*/api/v1/diets/[0-9a-f-]{36}")))
				.andExpect(jsonPath("$.id").isNotEmpty())
				.andExpect(jsonPath("$.athleteId").value(athleteId))
				.andExpect(jsonPath("$.coachId").isNotEmpty())
				.andExpect(jsonPath("$.objective").value("HYPERTROPHY"))
				.andExpect(jsonPath("$.calories").value(2500.0))
				.andExpect(jsonPath("$.protein").value(180.0))
				.andExpect(jsonPath("$.carbohydrates").value(250.0))
				.andExpect(jsonPath("$.fat").value(80.0))
				.andExpect(jsonPath("$.status").value("DRAFT"))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.readOnly").value(false))
				.andExpect(jsonPath("$.deleted").value(false));
	}

	@Test
	void rejeitaRequisicaoSemObjetivo() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coachToken);
		String invalid = """
				{
				  "athleteId": "%s",
				  "calories": 2500,
				  "protein": 180,
				  "carbohydrates": 250,
				  "fat": 80
				}
				""".formatted(athleteId);

		mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(invalid))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.objective").exists());
	}

	@Test
	void rejeitaMacronutrientesInvalidos() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coachToken);
		String invalid = """
				{
				  "athleteId": "%s",
				  "objective": "HYPERTROPHY",
				  "calories": -100,
				  "protein": 0,
				  "carbohydrates": 250,
				  "fat": 80
				}
				""".formatted(athleteId);

		mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(invalid))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.calories").exists())
				.andExpect(jsonPath("$.fields.protein").exists());
	}

	@Test
	void retornaVersaoMaisRecenteDoAtleta() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coachToken);

		mockMvc.perform(post("/api/v1/diets").header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequestJson(athleteId)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.athleteId").value(athleteId))
				.andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void retornaHistoricoDeVersoesDoAtleta() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coachToken);

		mockMvc.perform(post("/api/v1/diets").header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequestJson(athleteId)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/api/v1/diets/history").param("athleteId", athleteId)
						.header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].version").value(1));
	}

	@Test
	void retorna404ParaDietaInexistente() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach"));
		mockMvc.perform(get("/api/v1/diets/{id}", UUID.randomUUID())
						.header("Authorization", bearer(coachToken)))
				.andExpect(status().isNotFound());
	}

	// ---- T-058 item 2: autorização ----

	@Test
	void coachNaoGravaDietaParaAtletaDeOutroCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);

		// Coach B tenta criar dieta para um atleta do coach A -> 404 (service valida posse).
		mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequestJson(athleteOfA)))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoLeDietaDeAtletaDeOutroCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);

		// Coach B tenta ler a dieta de um atleta do coach A -> 403 (guard valida posse via SpEL).
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteOfA)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isForbidden());
	}

	@Test
	void coachIdForjadoNoPayloadNaoConcedeAcessoAAtletaDeOutroCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);

		// Coach B forja um coachId no body, mas ele é ignorado (resolvido do JWT
		// = coach B) e o atleta não pertence a B -> 404 (service valida posse, não vaza existência).
		String forged = validRequestJson(athleteOfA)
				.replace("{", "{\"coachId\": \"%s\",".formatted(UUID.randomUUID().toString()));
		mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(forged))
				.andExpect(status().isNotFound());
	}

	// ---- T-058 item 3 (revisão): anti-IDOR em endpoints por {id} ----

	@Test
	void coachNaoLeDietaDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);

		// Coach A cria uma dieta para o próprio atleta e captura o id.
		MvcResult created = mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachA))
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequestJson(athleteOfA)))
				.andExpect(status().isCreated())
				.andReturn();
		String dietId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

		// Coach B tenta ler a dieta do atleta do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(get("/api/v1/diets/{id}", dietId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());
	}

	// ---- T-030: balanço energético da dieta ----

	private String createDiet(String coachToken, String athleteId) throws Exception {
		MvcResult created = mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequestJson(athleteId)))
				.andExpect(status().isCreated())
				.andReturn();
		return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
	}

	@Test
	void balancoEnergeticoSemAvaliacaoRetorna409() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String dietId = createDiet(coach, athleteId);

		mockMvc.perform(get("/api/v1/diets/{id}/energy-balance", dietId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isConflict());
	}

	@Test
	void balancoEnergeticoUsaOGetDaAvaliacaoMaisRecente() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String dietId = createDiet(coach, athleteId);

		// Atleta: mulher nascida em 1995-07-20 -> 31 anos em 2026-09-01.
		// TMB = 10·60 + 6,25·165 − 5·31 − 161 = 1315; GET = 1315,25 × 1,2 -> 1578.
		mockMvc.perform(post("/api/v1/assessments")
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "assessmentDate": "2026-09-01",
								  "weightKg": 60,
								  "heightCm": 165
								}
								""".formatted(athleteId)))
				.andExpect(status().isCreated());

		// Dieta de 2500 kcal contra GET 1655 (Harris-Benedict padrão, T-116): superávit de 845 kcal.
		mockMvc.perform(get("/api/v1/diets/{id}/energy-balance", dietId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dietId").value(dietId))
				.andExpect(jsonPath("$.tmbKcal").value(1379))
				.andExpect(jsonPath("$.getKcal").value(1655))
				.andExpect(jsonPath("$.balanceKcal").value(845))
				.andExpect(jsonPath("$.classification").value("SURPLUS"))
				.andExpect(jsonPath("$.basedOnAssessmentDate").value("2026-09-01"));
	}

	@Test
	void coachNaoVeBalancoDeDietaDeOutroCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String dietId = createDiet(coachA, registerAthlete(mockMvc, coachA));

		mockMvc.perform(get("/api/v1/diets/{id}/energy-balance", dietId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());
	}

	// ---- T-030: visão do atleta ----

	@Autowired
	private com.fitness.procoach.security.application.AuthService authService;

	private String athleteToken(String athleteId) {
		return authService.registerAthleteCredential(uniqueEmail("atleta"), "senha-Forte-123", java.util.UUID.fromString(athleteId))
				.tokens().accessToken();
	}

	private void registerAssessment(String coach, String athleteId) throws Exception {
		mockMvc.perform(post("/api/v1/assessments")
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "assessmentDate": "2026-09-01",
								  "weightKg": 60,
								  "heightCm": 165
								}
								""".formatted(athleteId)))
				.andExpect(status().isCreated());
	}

	@Test
	void atletaVeOProprioBalancoEnergetico() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		// O atleta só vê o balanço da dieta que o coach aprovou.
		approve(coach, createDiet(coach, athleteId));
		registerAssessment(coach, athleteId);

		mockMvc.perform(get("/api/v1/diets/energy-balance").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteToken(athleteId))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.getKcal").value(1655))
				.andExpect(jsonPath("$.balanceKcal").value(845))
				.andExpect(jsonPath("$.classification").value("SURPLUS"));
	}

	@Test
	void atletaNaoVeBalancoDeOutroAtleta() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteA = registerAthlete(mockMvc, coach);
		String athleteB = registerAthlete(mockMvc, coach);
		createDiet(coach, athleteB);
		registerAssessment(coach, athleteB);

		mockMvc.perform(get("/api/v1/diets/energy-balance").param("athleteId", athleteB)
						.header("Authorization", bearer(athleteToken(athleteA))))
				.andExpect(status().isForbidden());
	}

	@Test
	void coachVeBalancoDoAtletaDaPropriaCarteiraEOutroCoachNao() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteId = registerAthlete(mockMvc, coachA);
		createDiet(coachA, athleteId);
		registerAssessment(coachA, athleteId);

		mockMvc.perform(get("/api/v1/diets/energy-balance").param("athleteId", athleteId)
						.header("Authorization", bearer(coachA)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/diets/energy-balance").param("athleteId", athleteId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isForbidden());
	}

	// ---- visão do atleta: só a dieta que o coach aprovou ----

	private void changeDietStatus(String coach, String dietId, String status) throws Exception {
		mockMvc.perform(post("/api/v1/diets/{id}/status", dietId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"status\": \"%s\" }".formatted(status)))
				.andExpect(status().isOk());
	}

	private void approve(String coach, String dietId) throws Exception {
		changeDietStatus(coach, dietId, "IN_REVIEW");
		changeDietStatus(coach, dietId, "APPROVED");
	}

	@Test
	void atletaSoVeADietaDepoisDeAprovada() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteToken = athleteToken(athleteId);
		String dietId = createDiet(coach, athleteId);

		// Rascunho: o coach vê, o atleta não.
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId).header("Authorization", bearer(coach)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/v1/diets/history").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isEmpty());

		approve(coach, dietId);

		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("APPROVED"));
		mockMvc.perform(get("/api/v1/diets/history").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(jsonPath("$.length()").value(1));
	}

	@Test
	void atletaContinuaVendoAAprovadaEnquantoOCoachEditaNovaVersao() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteToken = athleteToken(athleteId);
		String v1 = createDiet(coach, athleteId);
		approve(coach, v1);

		mockMvc.perform(post("/api/v1/diets/{id}/versions", v1)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "objective": "HYPERTROPHY", "calories": 2600, "protein": 180,
								  "carbohydrates": 260, "fat": 80, "changeReason": "ajuste" }
								"""))
				.andExpect(status().isCreated());

		// Coach vê a v2 em rascunho; o atleta segue com a v1 aprovada.
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId).header("Authorization", bearer(coach)))
				.andExpect(jsonPath("$.version").value(2));
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void balancoDoAtletaIgnoraDietaEmRascunho() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteToken = athleteToken(athleteId);
		String dietId = createDiet(coach, athleteId);
		registerAssessment(coach, athleteId);

		mockMvc.perform(get("/api/v1/diets/energy-balance").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/v1/diets/energy-balance").param("athleteId", athleteId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk());

		approve(coach, dietId);

		mockMvc.perform(get("/api/v1/diets/energy-balance").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.classification").value("SURPLUS"));
	}

	@Test
	void bloqueiaMutacaoDeRefeicoesEItensForaDeDraftCom409() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String dietId = createDiet(coach, athleteId);

		MvcResult mealResult = mockMvc.perform(post("/api/v1/diets/{id}/meals", dietId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "name": "Café da manhã", "order": 1, "time": "07:00" }
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		String mealId = JsonPath.read(mealResult.getResponse().getContentAsString(), "$.meals[0].id");

		MvcResult itemResult = mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietId, mealId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "foodId": "taco-1", "name": "Ovo", "source": "TACO",
								  "kind": "FOOD", "state": "RAW", "quantityG": 100,
								  "calories": 143, "protein": 13, "carbohydrates": 1.6, "fat": 9.5
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String itemId = JsonPath.read(itemResult.getResponse().getContentAsString(), "$.meals[0].items[0].id");

		// Move para IN_REVIEW: todas as mutações devem retornar 409 Conflict
		changeDietStatus(coach, dietId, "IN_REVIEW");

		mockMvc.perform(post("/api/v1/diets/{id}/meals", dietId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "name": "Almoço", "order": 2, "time": "12:00" }
								"""))
				.andExpect(status().isConflict());

		mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietId, mealId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "foodId": "taco-2", "name": "Arroz", "source": "TACO",
								  "kind": "FOOD", "state": "RAW", "quantityG": 100,
								  "calories": 130, "protein": 2.7, "carbohydrates": 28, "fat": 0.3
								}
								"""))
				.andExpect(status().isConflict());

		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, mealId, itemId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isConflict());

		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}", dietId, mealId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isConflict());

		// Move para APPROVED: mutação continua bloqueada com 409 Conflict
		changeDietStatus(coach, dietId, "APPROVED");

		mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietId, mealId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "foodId": "taco-2", "name": "Arroz", "source": "TACO",
								  "kind": "FOOD", "state": "RAW", "quantityG": 100,
								  "calories": 130, "protein": 2.7, "carbohydrates": 28, "fat": 0.3
								}
								"""))
				.andExpect(status().isConflict());
	}

	@Test
	void aprovarV2ArquivaV1Automaticamente() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String v1 = createDiet(coach, athleteId);
		approve(coach, v1);

		MvcResult v2Result = mockMvc.perform(post("/api/v1/diets/{id}/versions", v1)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "objective": "HYPERTROPHY", "calories": 2700, "protein": 190,
								  "carbohydrates": 280, "fat": 85, "changeReason": "ajuste de fase" }
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		String v2 = JsonPath.read(v2Result.getResponse().getContentAsString(), "$.id");

		approve(coach, v2);

		mockMvc.perform(get("/api/v1/diets/history").param("athleteId", athleteId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == '" + v1 + "')].status").value("ARCHIVED"))
				.andExpect(jsonPath("$[?(@.id == '" + v2 + "')].status").value("APPROVED"));
	}

	// ---- T-112 (#254): targetMacros vs totals, PUT MealItem e warnings unificados ----

	@Test
	void mantemTargetMacrosIntactoAoAdicionarEditarRemoverItensENovaVersao() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		registerAssessment(coach, athleteId); // TMB = 1315, GET = 1578
		String dietId = createDiet(coach, athleteId); // metas: 2500 kcal, 180 P, 250 C, 80 G

		MvcResult mealResult = mockMvc.perform(post("/api/v1/diets/{id}/meals", dietId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "name": "Café da manhã", "order": 1, "time": "07:00" }
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.targets.calories").value(2500.0))
				.andExpect(jsonPath("$.totals.calories").value(2500.0))
				.andReturn();
		String mealId = JsonPath.read(mealResult.getResponse().getContentAsString(), "$.meals[0].id");

		// Adiciona 100g de ovo (143 kcal): targets permanece 2500, totals vira 143
		MvcResult addedItem = mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietId, mealId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "foodId": "taco-1", "name": "Ovo", "source": "TACO",
								  "kind": "FOOD", "state": "RAW", "quantityG": 100,
								  "householdMeasure": "2 unidades", "preparation": "cozido",
								  "calories": 143, "protein": 13, "carbohydrates": 1.6, "fat": 9.5
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targets.calories").value(2500.0))
				.andExpect(jsonPath("$.targets.protein").value(180.0))
				.andExpect(jsonPath("$.totals.calories").value(143.0))
				.andExpect(jsonPath("$.totals.protein").value(13.0))
				.andExpect(jsonPath("$.warnings[?(@.code == 'LOW_CALORIES_VS_TMB')]").exists())
				.andExpect(jsonPath("$.warnings[?(@.code == 'AGGRESSIVE_DEFICIT')]").exists())
				.andReturn();
		String itemId = JsonPath.read(addedItem.getResponse().getContentAsString(), "$.meals[0].items[0].id");

		// Energy balance usa calculateTotalsFromMeals() (143 kcal contra GET 1655 -> DEFICIT -1512)
		mockMvc.perform(get("/api/v1/diets/{id}/energy-balance", dietId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.calories").value(143.0))
				.andExpect(jsonPath("$.balanceKcal").value(-1512))
				.andExpect(jsonPath("$.classification").value("DEFICIT"));

		// Edita MealItem via PUT: atualiza snapshot, recalcula totals, preserva targets e registra AuditLog
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, mealId, itemId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "quantityG": 200,
								  "householdMeasure": "4 unidades",
								  "preparation": "mexido",
								  "calories": 286,
								  "protein": 26,
								  "carbohydrates": 3.2,
								  "fat": 19
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targets.calories").value(2500.0))
				.andExpect(jsonPath("$.totals.calories").value(286.0))
				.andExpect(jsonPath("$.totals.protein").value(26.0))
				.andExpect(jsonPath("$.meals[0].items[0].id").value(itemId))
				.andExpect(jsonPath("$.meals[0].items[0].quantityG").value(200.0))
				.andExpect(jsonPath("$.meals[0].items[0].householdMeasure").value("4 unidades"))
				.andExpect(jsonPath("$.meals[0].items[0].preparation").value("mexido"));

		// Confirma AuditLog MEAL_ITEM_UPDATED no histórico do atleta
		mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.eventType == 'MEAL_ITEM_UPDATED')]").exists());

		// Nova versão v2 preserva novas metas (2700 kcal) e copia itens (totais = 286 kcal)
		MvcResult v2Result = mockMvc.perform(post("/api/v1/diets/{id}/versions", dietId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "objective": "BULKING",
								  "calories": 2700,
								  "protein": 190,
								  "carbohydrates": 280,
								  "fat": 85,
								  "changeReason": "Ajuste para bulking mantendo refeição base"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.version").value(2))
				.andExpect(jsonPath("$.targets.calories").value(2700.0))
				.andExpect(jsonPath("$.totals.calories").value(286.0))
				.andExpect(jsonPath("$.meals[0].items[0].quantityG").value(200.0))
				.andReturn();
		String v2Id = JsonPath.read(v2Result.getResponse().getContentAsString(), "$.id");
		String v2MealId = JsonPath.read(v2Result.getResponse().getContentAsString(), "$.meals[0].id");
		String v2ItemId = JsonPath.read(v2Result.getResponse().getContentAsString(), "$.meals[0].items[0].id");

		// v1 congelada (readOnly) bloqueia PUT de item com 409 Conflict
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, mealId, itemId)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "quantityG": 300, "calories": 429, "protein": 39, "carbohydrates": 4.8, "fat": 28.5
								}
								"""))
				.andExpect(status().isConflict());

		// Ao remover o item da v2, totals volta ao fallback de targetMacros (2700 kcal)
		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", v2Id, v2MealId, v2ItemId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targets.calories").value(2700.0))
				.andExpect(jsonPath("$.totals.calories").value(2700.0));
	}

	@Test
	void edicaoDeMealItemBloqueiaForaDeDraftAntiIdorERbac() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteId = registerAthlete(mockMvc, coachA);
		String athleteJwt = athleteToken(athleteId);
		String dietId = createDiet(coachA, athleteId);

		MvcResult mealResult = mockMvc.perform(post("/api/v1/diets/{id}/meals", dietId)
						.header("Authorization", bearer(coachA))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "name": "Almoço", "order": 1, "time": "12:00" }
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		String mealId = JsonPath.read(mealResult.getResponse().getContentAsString(), "$.meals[0].id");

		MvcResult itemResult = mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietId, mealId)
						.header("Authorization", bearer(coachA))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "foodId": "taco-2", "name": "Arroz", "source": "TACO",
								  "kind": "FOOD", "state": "RAW", "quantityG": 100,
								  "calories": 130, "protein": 2.7, "carbohydrates": 28, "fat": 0.3
								}
								"""))
				.andExpect(status().isOk())
				.andReturn();
		String itemId = JsonPath.read(itemResult.getResponse().getContentAsString(), "$.meals[0].items[0].id");

		String updateBody = """
				{
				  "quantityG": 150, "calories": 195, "protein": 4.05, "carbohydrates": 42, "fat": 0.45
				}
				""";

		// Atleta -> 403 Forbidden
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, mealId, itemId)
						.header("Authorization", bearer(athleteJwt))
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateBody))
				.andExpect(status().isForbidden());

		// Outro coach -> 404 Not Found (anti-IDOR)
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, mealId, itemId)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateBody))
				.andExpect(status().isNotFound());

		// Item inexistente -> 404 Not Found
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, mealId, UUID.randomUUID())
						.header("Authorization", bearer(coachA))
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateBody))
				.andExpect(status().isNotFound());

		// quantityG inválido (<= 0) -> 400 Bad Request
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, mealId, itemId)
						.header("Authorization", bearer(coachA))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "quantityG": 0, "calories": 130, "protein": 2.7, "carbohydrates": 28, "fat": 0.3
								}
								"""))
				.andExpect(status().isBadRequest());

		// Transição para IN_REVIEW -> 409 Conflict ao tentar editar item
		changeDietStatus(coachA, dietId, "IN_REVIEW");
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, mealId, itemId)
						.header("Authorization", bearer(coachA))
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateBody))
				.andExpect(status().isConflict());
	}

	@Test
	void preValidaWarningsComoFonteUnicaNoBackendComIsolamentoDeCarteira() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteId = registerAthlete(mockMvc, coachA);
		registerAssessment(coachA, athleteId); // peso = 60kg, TMB = 1315, GET = 1578

		// Dieta com carboidrato zero, calorias abaixo da TMB (1100 < 1315) e déficit agressivo (-30.3%)
		mockMvc.perform(post("/api/v1/diets/warnings")
						.header("Authorization", bearer(coachA))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "calories": 1100,
								  "protein": 80,
								  "carbohydrates": 0,
								  "fat": 85,
								  "fiberG": 12
								}
								""".formatted(athleteId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.code == 'ZERO_CARBOHYDRATE')]").exists())
				.andExpect(jsonPath("$[?(@.code == 'LOW_CALORIES_VS_TMB')]").exists())
				.andExpect(jsonPath("$[?(@.code == 'AGGRESSIVE_DEFICIT')]").exists())
				.andExpect(jsonPath("$[?(@.code == 'PROTEIN_BELOW_RANGE')]").exists())
				.andExpect(jsonPath("$[?(@.code == 'FIBER_BELOW_RECOMMENDATION')]").exists());

		// Coach B não pode pré-validar usando athleteId da carteira do Coach A -> 404
		mockMvc.perform(post("/api/v1/diets/warnings")
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "calories": 2000,
								  "protein": 150,
								  "carbohydrates": 200,
								  "fat": 65
								}
								""".formatted(athleteId)))
				.andExpect(status().isNotFound());
	}
}
