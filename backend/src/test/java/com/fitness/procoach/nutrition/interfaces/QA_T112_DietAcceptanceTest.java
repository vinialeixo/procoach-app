package com.fitness.procoach.nutrition.interfaces;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerAthlete;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.security.application.AuthService;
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
 * QA independente — T-112 (GitHub #254):
 * testes adversariais derivados dos critérios de aceite e regras inegociáveis do AGENTS.md.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QA_T112_DietAcceptanceTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	private String athleteToken(String athleteId) {
		return authService.registerAthleteCredential(
						uniqueEmail("qa-atleta"), "senha-Forte-123", UUID.fromString(athleteId))
				.tokens().accessToken();
	}

	private String createDiet(String coachToken, String athleteId, double kcal, double p, double c, double f)
			throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "objective": "CUTTING",
								  "calories": %s,
								  "protein": %s,
								  "carbohydrates": %s,
								  "fat": %s
								}
								""".formatted(athleteId, kcal, p, c, f)))
				.andExpect(status().isCreated())
				.andReturn();
		return JsonPath.read(res.getResponse().getContentAsString(), "$.id");
	}

	private String addMeal(String coachToken, String dietId, String name, int order) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/diets/{id}/meals", dietId)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "name": "%s", "order": %d, "time": "08:00" }
								""".formatted(name, order)))
				.andExpect(status().isCreated())
				.andReturn();
		List<String> ids = JsonPath.read(res.getResponse().getContentAsString(), "$.meals[*].id");
		return ids.get(ids.size() - 1);
	}

	private String addItem(String coachToken, String dietId, String mealId, String name,
			double qty, double kcal, double p, double c, double f) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", dietId, mealId)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "foodId": "taco:%s",
								  "name": "%s",
								  "source": "TACO",
								  "kind": "FOOD",
								  "state": "RAW",
								  "quantityG": %s,
								  "householdMeasure": "1 porção",
								  "preparation": "cozido",
								  "calories": %s,
								  "protein": %s,
								  "carbohydrates": %s,
								  "fat": %s
								}
								""".formatted(name.toLowerCase(), name, qty, kcal, p, c, f)))
				.andExpect(status().isOk())
				.andReturn();
		List<String> ids = JsonPath.read(res.getResponse().getContentAsString(),
				"$.meals[?(@.id == '" + mealId + "')].items[?(@.name == '" + name + "')].id");
		return ids.get(0);
	}

	private void registerAssessment(String coachToken, String athleteId) throws Exception {
		mockMvc.perform(post("/api/v1/assessments")
						.header("Authorization", bearer(coachToken))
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

	private void changeStatus(String coachToken, String dietId, String statusValue) throws Exception {
		mockMvc.perform(post("/api/v1/diets/{id}/status", dietId)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"status\": \"%s\" }".formatted(statusValue)))
				.andExpect(status().isOk());
	}

	// ---- Critério 1: targetMacros intacto vs totals e fallback ----

	@Test
	void persistenciaMantemTargetMacrosSeparadoDeTotalsEmMultiplasRefeicoesEFallbackAoEsvaziar() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("qa-coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		registerAssessment(coach, athleteId); // GET = 1578
		String dietId = createDiet(coach, athleteId, 2400, 180, 240, 80);

		String meal1 = addMeal(coach, dietId, "Café", 1);
		String meal2 = addMeal(coach, dietId, "Almoço", 2);
		String item1 = addItem(coach, dietId, meal1, "Ovo", 100, 143, 13, 1.6, 9.5);
		String item2 = addItem(coach, dietId, meal2, "Frango", 200, 330, 62, 0.2, 7.2);

		// Releitura do banco (GET /{id}) confirma persistência separada de target_* vs totals
		mockMvc.perform(get("/api/v1/diets/{id}", dietId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targets.calories").value(2400.0))
				.andExpect(jsonPath("$.targets.protein").value(180.0))
				.andExpect(jsonPath("$.totals.calories").value(473.0))
				.andExpect(jsonPath("$.totals.protein").value(75.0))
				.andExpect(jsonPath("$.energyBalance.balanceKcal").value(-1105));

		// Remove todos os itens: totals e energyBalance voltam para targetMacros (2400 vs 1578 = +822 SURPLUS)
		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, meal1, item1)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totals.calories").value(330.0));

		mockMvc.perform(delete("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", dietId, meal2, item2)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targets.calories").value(2400.0))
				.andExpect(jsonPath("$.totals.calories").value(2400.0))
				.andExpect(jsonPath("$.energyBalance.balanceKcal").value(822))
				.andExpect(jsonPath("$.energyBalance.classification").value("SURPLUS"));
	}

	// ---- Critério 2: versionamento imutável e visão do atleta ----

	@Test
	void atletaVeTargetsETotalsDaVersaoAprovadaEnquantoCoachEditaRascunhoV2() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("qa-coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteJwt = athleteToken(athleteId);

		String v1 = createDiet(coach, athleteId, 2000, 150, 200, 65);
		String v1Meal = addMeal(coach, v1, "Café", 1);
		addItem(coach, v1, v1Meal, "Ovo", 100, 143, 13, 1.6, 9.5);
		changeStatus(coach, v1, "IN_REVIEW");
		changeStatus(coach, v1, "APPROVED");

		// Cria v2 em DRAFT com novas metas e edita o item copiado
		MvcResult v2Res = mockMvc.perform(post("/api/v1/diets/{id}/versions", v1)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "objective": "BULKING",
								  "calories": 2800,
								  "protein": 200,
								  "carbohydrates": 320,
								  "fat": 80,
								  "changeReason": "Nova fase"
								}
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		String v2 = JsonPath.read(v2Res.getResponse().getContentAsString(), "$.id");
		String v2Meal = JsonPath.read(v2Res.getResponse().getContentAsString(), "$.meals[0].id");
		String v2Item = JsonPath.read(v2Res.getResponse().getContentAsString(), "$.meals[0].items[0].id");

		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", v2, v2Meal, v2Item)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "quantityG": 200, "calories": 286, "protein": 26, "carbohydrates": 3.2, "fat": 19 }
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targets.calories").value(2800.0))
				.andExpect(jsonPath("$.totals.calories").value(286.0));

		// Atleta continua vendo v1 APPROVED intacta (targets=2000, totals=143)
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.targets.calories").value(2000.0))
				.andExpect(jsonPath("$.totals.calories").value(143.0));
	}

	// ---- Critério 3: edição de MealItem — bordas, cross-diet, ordem e auditoria ----

	@Test
	void edicaoDeMealItemPreservaOrdemMetadadosERejeitaCrossDietOuCamposInvalidos() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("qa-coach"));
		String athlete1 = registerAthlete(mockMvc, coach);
		String athlete2 = registerAthlete(mockMvc, coach);

		String diet1 = createDiet(coach, athlete1, 2200, 160, 220, 70);
		String diet2 = createDiet(coach, athlete2, 2200, 160, 220, 70);
		String meal1 = addMeal(coach, diet1, "Café", 1);
		String meal2 = addMeal(coach, diet2, "Almoço", 1);
		String itemA = addItem(coach, diet1, meal1, "Ovo", 100, 143, 13, 1.6, 9.5);
		String itemB = addItem(coach, diet1, meal1, "Arroz", 100, 130, 2.7, 28, 0.3);

		// mealId de outra dieta do mesmo coach -> 404 Not Found
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", diet1, meal2, itemA)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "quantityG": 150, "calories": 214, "protein": 19.5, "carbohydrates": 2.4, "fat": 14.2 }
								"""))
				.andExpect(status().isNotFound());

		// calories = 0 (domínio Macronutrients exige > 0) -> 400 Bad Request
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", diet1, meal1, itemA)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "quantityG": 150, "calories": 0, "protein": 10, "carbohydrates": 10, "fat": 5 }
								"""))
				.andExpect(status().isBadRequest());

		// todos os macros zerados -> 400 Bad Request
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", diet1, meal1, itemA)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "quantityG": 150, "calories": 100, "protein": 0, "carbohydrates": 0, "fat": 0 }
								"""))
				.andExpect(status().isBadRequest());

		// Valores negativos -> 400 Bad Request
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", diet1, meal1, itemA)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "quantityG": -50, "calories": 100, "protein": -1, "carbohydrates": 10, "fat": 5 }
								"""))
				.andExpect(status().isBadRequest());

		// Edição válida preserva ambos os itens e metadados (id, name, source) sem depender de ordem de UUID
		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}", diet1, meal1, itemA)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "coachId": "%s",
								  "quantityG": 150,
								  "householdMeasure": "3 unidades",
								  "preparation": "omelete",
								  "calories": 214.5,
								  "protein": 19.5,
								  "carbohydrates": 2.4,
								  "fat": 14.25
								}
								""".formatted(UUID.randomUUID())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.meals[0].items.length()").value(2))
				.andExpect(jsonPath("$.meals[0].items[?(@.id == '" + itemA + "')].name").value("Ovo"))
				.andExpect(jsonPath("$.meals[0].items[?(@.id == '" + itemA + "')].source").value("TACO"))
				.andExpect(jsonPath("$.meals[0].items[?(@.id == '" + itemA + "')].quantityG").value(150.0))
				.andExpect(jsonPath("$.meals[0].items[?(@.id == '" + itemB + "')].name").value("Arroz"))
				.andExpect(jsonPath("$.totals.calories").value(344.5))
				.andExpect(jsonPath("$.targets.calories").value(2200.0));
	}

	// ---- Critério 4: warnings unificados, ordenação e zero AuditLog em leitura ----

	@Test
	void preValidacaoDeWarningsOrdenaPorSeveridadeENaoGeraAuditLog() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("qa-coach"));
		String athleteId = registerAthlete(mockMvc, coach);

		MvcResult beforeHistory = mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andReturn();
		List<?> eventsBefore = JsonPath.read(beforeHistory.getResponse().getContentAsString(), "$");

		// Proteína 0 (CRITICAL), carbo 0 (WARNING), fibra 10 (INFO) -> ordem CRITICAL -> WARNING -> INFO
		mockMvc.perform(post("/api/v1/diets/warnings")
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "calories": 900,
								  "protein": 0,
								  "carbohydrates": 0,
								  "fat": 100,
								  "fiberG": 10
								}
								""".formatted(athleteId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].code").value("ZERO_PROTEIN"))
				.andExpect(jsonPath("$[0].severity").value("CRITICAL"))
				.andExpect(jsonPath("$[1].code").value("ZERO_CARBOHYDRATE"))
				.andExpect(jsonPath("$[1].severity").value("WARNING"))
				.andExpect(jsonPath("$[2].code").value("FIBER_BELOW_RECOMMENDATION"))
				.andExpect(jsonPath("$[2].severity").value("INFO"));

		// Endpoint read-only não deve gravar nenhum AuditLog
		MvcResult afterHistory = mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteId)
						.header("Authorization", bearer(coach)))
				.andExpect(status().isOk())
				.andReturn();
		List<?> eventsAfter = JsonPath.read(afterHistory.getResponse().getContentAsString(), "$");
		assertThat(eventsAfter).hasSameSizeAs(eventsBefore);
	}

	@Test
	void endpointsT112ExigemAutenticacaoERbacDeCoach() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("qa-coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteJwt = athleteToken(athleteId);

		// Anônimo -> 401
		mockMvc.perform(post("/api/v1/diets/warnings")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"calories\": 2000, \"protein\": 150, \"carbohydrates\": 200, \"fat\": 65 }"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(put("/api/v1/diets/{id}/meals/{mealId}/items/{itemId}",
						UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"quantityG\": 100, \"calories\": 143, \"protein\": 13, \"carbohydrates\": 1.6, \"fat\": 9.5 }"))
				.andExpect(status().isUnauthorized());

		// Atleta -> 403 em /warnings
		mockMvc.perform(post("/api/v1/diets/warnings")
						.header("Authorization", bearer(athleteJwt))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"calories\": 2000, \"protein\": 150, \"carbohydrates\": 200, \"fat\": 65 }"))
				.andExpect(status().isForbidden());
	}
}
