package com.fitness.procoach.nutrition.interfaces;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerAthlete;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.audit.domain.AuditLog;
import com.fitness.procoach.security.application.AuthService;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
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
 * Testes de integração de versionamento imutável (v1→v2→v3), fluxo de status e
 * aprovação da dieta e histórico de auditoria append-only (T-035 / Issue #74).
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DietVersioningAndApprovalIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	@Autowired
	private AuditService auditService;

	private String athleteToken(String athleteId) {
		return authService.registerAthleteCredential(
						uniqueEmail("atleta-v"), "senha-Forte-123", UUID.fromString(athleteId))
				.tokens().accessToken();
	}

	private MvcResult createDietV1(String coachToken, String athleteId, String objective,
			double calories, double protein, double carbs, double fat) throws Exception {
		return mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s",
								  "objective": "%s",
								  "calories": %s,
								  "protein": %s,
								  "carbohydrates": %s,
								  "fat": %s
								}
								""".formatted(athleteId, objective, calories, protein, carbs, fat)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	private MvcResult createDietVersion(String coachToken, String sourceDietId, String objective,
			double calories, double protein, double carbs, double fat, String changeReason) throws Exception {
		return mockMvc.perform(post("/api/v1/diets/{id}/versions", sourceDietId)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "objective": "%s",
								  "calories": %s,
								  "protein": %s,
								  "carbohydrates": %s,
								  "fat": %s,
								  "changeReason": "%s"
								}
								""".formatted(objective, calories, protein, carbs, fat, changeReason)))
				.andExpect(status().isCreated())
				.andReturn();
	}

	private void changeStatusOk(String coachToken, String dietId, String newStatus) throws Exception {
		mockMvc.perform(post("/api/v1/diets/{id}/status", dietId)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"status\": \"%s\" }".formatted(newStatus)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(newStatus));
	}

	private void changeStatusExpectConflict(String coachToken, String dietId, String invalidStatus) throws Exception {
		mockMvc.perform(post("/api/v1/diets/{id}/status", dietId)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"status\": \"%s\" }".formatted(invalidStatus)))
				.andExpect(status().isConflict());
	}

	// ---- Critério 1: Versionamento imutável v1 -> v2 -> v3 sem sobrescrever ----

	@Test
	void encadeiaVersoesV1V2V3SemSobrescreverEPreservaVersoesAnterioresIntactas() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach-chain"));
		String athleteId = registerAthlete(mockMvc, coachToken);

		// Cria v1 com refeição, item e suplemento
		MvcResult v1Res = createDietV1(coachToken, athleteId, "CUTTING", 2000, 160, 180, 65);
		String v1Id = JsonPath.read(v1Res.getResponse().getContentAsString(), "$.id");

		MvcResult mealRes = mockMvc.perform(post("/api/v1/diets/{id}/meals", v1Id)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"name\": \"Café da manhã\", \"order\": 1, \"time\": \"07:00\" }"))
				.andExpect(status().isCreated())
				.andReturn();
		String v1MealId = JsonPath.read(mealRes.getResponse().getContentAsString(), "$.meals[0].id");

		mockMvc.perform(post("/api/v1/diets/{id}/meals/{mealId}/items", v1Id, v1MealId)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "foodId": "taco-ovo", "name": "Ovo", "source": "TACO",
								  "kind": "FOOD", "state": "RAW", "quantityG": 100,
								  "calories": 143, "protein": 13, "carbohydrates": 1.6, "fat": 9.5
								}
								"""))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/diets/{id}/supplements", v1Id)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "name": "Creatina", "dose": "5g", "timing": "Pós-treino", "countsTowardMacros": false }
								"""))
				.andExpect(status().isCreated());

		// Tentar criar uma segunda v1 para o mesmo atleta -> 409 Conflict
		mockMvc.perform(post("/api/v1/diets")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "athleteId": "%s", "objective": "BULKING",
								  "calories": 3000, "protein": 200, "carbohydrates": 350, "fat": 90
								}
								""".formatted(athleteId)))
				.andExpect(status().isConflict());

		// Tentar criar v2 sem motivo (changeReason em branco) -> 400 Bad Request
		mockMvc.perform(post("/api/v1/diets/{id}/versions", v1Id)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "objective": "MAINTENANCE", "calories": 2400, "protein": 175,
								  "carbohydrates": 250, "fat": 75, "changeReason": "   "
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.changeReason").exists());

		// Cria v2 a partir de v1 e adiciona nova refeição na v2
		MvcResult v2Res = createDietVersion(coachToken, v1Id, "MAINTENANCE", 2400, 175, 250, 75,
				"Reavaliação mês 2");
		String v2Id = JsonPath.read(v2Res.getResponse().getContentAsString(), "$.id");
		assertThat(v2Res.getResponse().getHeader("Location")).contains("/api/v1/diets/" + v2Id);

		mockMvc.perform(post("/api/v1/diets/{id}/meals", v2Id)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"name\": \"Almoço\", \"order\": 2, \"time\": \"12:30\" }"))
				.andExpect(status().isCreated());

		// Cria v3 a partir de v2 e adiciona novo suplemento na v3
		MvcResult v3Res = createDietVersion(coachToken, v2Id, "BULKING", 2800, 195, 320, 82,
				"Transição para superávit");
		String v3Id = JsonPath.read(v3Res.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/v1/diets/{id}/supplements", v3Id)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "name": "Ômega 3", "dose": "2g", "timing": "Jantar", "countsTowardMacros": false }
								"""))
				.andExpect(status().isCreated());

		// Releitura de v1, v2 e v3 confirma encadeamento e imutabilidade das anteriores
		mockMvc.perform(get("/api/v1/diets/{id}", v1Id).header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.previousVersionId").doesNotExist())
				.andExpect(jsonPath("$.readOnly").value(true))
				.andExpect(jsonPath("$.objective").value("CUTTING"))
				.andExpect(jsonPath("$.targets.calories").value(2000.0))
				.andExpect(jsonPath("$.meals.length()").value(1))
				.andExpect(jsonPath("$.supplements.length()").value(1));

		mockMvc.perform(get("/api/v1/diets/{id}", v2Id).header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2))
				.andExpect(jsonPath("$.previousVersionId").value(v1Id))
				.andExpect(jsonPath("$.readOnly").value(true))
				.andExpect(jsonPath("$.objective").value("MAINTENANCE"))
				.andExpect(jsonPath("$.targets.calories").value(2400.0))
				.andExpect(jsonPath("$.changeReason").value("Reavaliação mês 2"))
				.andExpect(jsonPath("$.meals.length()").value(2))
				.andExpect(jsonPath("$.supplements.length()").value(1));

		mockMvc.perform(get("/api/v1/diets/{id}", v3Id).header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(3))
				.andExpect(jsonPath("$.previousVersionId").value(v2Id))
				.andExpect(jsonPath("$.readOnly").value(false))
				.andExpect(jsonPath("$.status").value("DRAFT"))
				.andExpect(jsonPath("$.objective").value("BULKING"))
				.andExpect(jsonPath("$.targets.calories").value(2800.0))
				.andExpect(jsonPath("$.changeReason").value("Transição para superávit"))
				.andExpect(jsonPath("$.meals.length()").value(2))
				.andExpect(jsonPath("$.supplements.length()").value(2));

		// Latest do coach aponta para v3; histórico contém as 3 versões encadeadas
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(v3Id))
				.andExpect(jsonPath("$.version").value(3));

		mockMvc.perform(get("/api/v1/diets/history").param("athleteId", athleteId)
						.header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[?(@.id == '" + v1Id + "')].version").value(1))
				.andExpect(jsonPath("$[?(@.id == '" + v2Id + "')].previousVersionId").value(v1Id))
				.andExpect(jsonPath("$[?(@.id == '" + v3Id + "')].previousVersionId").value(v2Id));

		// Versionar novamente a partir de v1 ou v2 congeladas -> 409 Conflict
		String retryBody = """
				{
				  "objective": "CUTTING", "calories": 2100, "protein": 170,
				  "carbohydrates": 200, "fat": 60, "changeReason": "Tentativa em versão antiga"
				}
				""";
		mockMvc.perform(post("/api/v1/diets/{id}/versions", v1Id)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(retryBody))
				.andExpect(status().isConflict());

		mockMvc.perform(post("/api/v1/diets/{id}/versions", v2Id)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(retryBody))
				.andExpect(status().isConflict());
	}

	// ---- Critério 2: Transições de status válidas e inválidas ----

	@Test
	void executaFluxoCompletoDeStatusEBloqueiaTransicoesInvalidasCom409() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach-status"));
		String athleteId = registerAthlete(mockMvc, coachToken);
		String athleteJwt = athleteToken(athleteId);

		MvcResult v1Res = createDietV1(coachToken, athleteId, "CUTTING", 2100, 165, 200, 65);
		String dietId = JsonPath.read(v1Res.getResponse().getContentAsString(), "$.id");

		// Payload sem status -> 400 Bad Request
		mockMvc.perform(post("/api/v1/diets/{id}/status", dietId)
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fields.status").exists());

		// A partir de DRAFT: somente IN_REVIEW é permitido
		changeStatusExpectConflict(coachToken, dietId, "DRAFT");
		changeStatusExpectConflict(coachToken, dietId, "APPROVED");
		changeStatusExpectConflict(coachToken, dietId, "ARCHIVED");
		changeStatusOk(coachToken, dietId, "IN_REVIEW");

		// A partir de IN_REVIEW: somente APPROVED é permitido
		changeStatusExpectConflict(coachToken, dietId, "DRAFT");
		changeStatusExpectConflict(coachToken, dietId, "IN_REVIEW");
		changeStatusExpectConflict(coachToken, dietId, "ARCHIVED");
		changeStatusOk(coachToken, dietId, "APPROVED");

		// A partir de APPROVED: somente ARCHIVED é permitido
		changeStatusExpectConflict(coachToken, dietId, "DRAFT");
		changeStatusExpectConflict(coachToken, dietId, "IN_REVIEW");
		changeStatusExpectConflict(coachToken, dietId, "APPROVED");
		changeStatusOk(coachToken, dietId, "ARCHIVED");

		// A partir de ARCHIVED (terminal): todas as transições são bloqueadas
		changeStatusExpectConflict(coachToken, dietId, "DRAFT");
		changeStatusExpectConflict(coachToken, dietId, "IN_REVIEW");
		changeStatusExpectConflict(coachToken, dietId, "APPROVED");
		changeStatusExpectConflict(coachToken, dietId, "ARCHIVED");

		// Regra T-089: com versão mais alta ARCHIVED, atleta recebe 404 (sem plano ativo)
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteJwt)))
				.andExpect(status().isNotFound());
	}

	@Test
	void bloqueiaTransicaoDeStatusEmVersaoCongeladaReadOnlyCom409() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach-frozen"));
		String athleteId = registerAthlete(mockMvc, coachToken);

		String v1Id = JsonPath.read(
				createDietV1(coachToken, athleteId, "CUTTING", 2000, 160, 180, 65).getResponse().getContentAsString(),
				"$.id");
		createDietVersion(coachToken, v1Id, "MAINTENANCE", 2300, 170, 230, 70, "Nova versão congela v1");

		// v1 agora é readOnly -> não pode mudar de status
		changeStatusExpectConflict(coachToken, v1Id, "IN_REVIEW");

		mockMvc.perform(get("/api/v1/diets/{id}", v1Id).header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DRAFT"))
				.andExpect(jsonPath("$.readOnly").value(true));
	}

	// ---- Critério 3: Aprovação exclusiva do coach (RBAC + anti-IDOR + superseding) ----

	@Test
	void somenteOCoachDonoDoAtletaPodeAprovarOuVersionarDieta() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-owner"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-intruder"));
		String athleteId = registerAthlete(mockMvc, coachA);
		String athleteJwt = athleteToken(athleteId);

		String v1Id = JsonPath.read(
				createDietV1(coachA, athleteId, "HYPERTROPHY", 2600, 185, 290, 75).getResponse().getContentAsString(),
				"$.id");
		changeStatusOk(coachA, v1Id, "IN_REVIEW");

		String approveBody = "{ \"status\": \"APPROVED\" }";
		String versionBody = """
				{
				  "objective": "HYPERTROPHY", "calories": 2700, "protein": 190,
				  "carbohydrates": 300, "fat": 80, "changeReason": "Tentativa não autorizada"
				}
				""";

		// Anônimo -> 401 Unauthorized
		mockMvc.perform(post("/api/v1/diets/{id}/status", v1Id)
						.contentType(MediaType.APPLICATION_JSON)
						.content(approveBody))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/diets/{id}/versions", v1Id)
						.contentType(MediaType.APPLICATION_JSON)
						.content(versionBody))
				.andExpect(status().isUnauthorized());

		// Atleta tentando aprovar ou versionar a própria dieta -> 403 Forbidden
		mockMvc.perform(post("/api/v1/diets/{id}/status", v1Id)
						.header("Authorization", bearer(athleteJwt))
						.contentType(MediaType.APPLICATION_JSON)
						.content(approveBody))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/{id}/versions", v1Id)
						.header("Authorization", bearer(athleteJwt))
						.contentType(MediaType.APPLICATION_JSON)
						.content(versionBody))
				.andExpect(status().isForbidden());

		// Outro coach (Coach B) tentando aprovar ou versionar dieta de atleta do Coach A -> 404 (anti-IDOR)
		mockMvc.perform(post("/api/v1/diets/{id}/status", v1Id)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(approveBody))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/v1/diets/{id}/versions", v1Id)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(versionBody))
				.andExpect(status().isNotFound());

		// Dieta segue em IN_REVIEW e invisível para o atleta
		mockMvc.perform(get("/api/v1/diets/{id}", v1Id).header("Authorization", bearer(coachA)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("IN_REVIEW"));
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteJwt)))
				.andExpect(status().isNotFound());

		// Coach A (dono) aprova -> 200 OK e atleta passa a visualizar
		changeStatusOk(coachA, v1Id, "APPROVED");
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(v1Id))
				.andExpect(jsonPath("$.status").value("APPROVED"));
	}

	@Test
	void aprovarVersoesSubsequentesV1V2V3ArquivaAnteriorEAtualizaVisaoDoAtleta() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach-sup"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteJwt = athleteToken(athleteId);

		// v1 criada e aprovada
		String v1Id = JsonPath.read(
				createDietV1(coach, athleteId, "CUTTING", 2000, 160, 180, 65).getResponse().getContentAsString(),
				"$.id");
		changeStatusOk(coach, v1Id, "IN_REVIEW");
		changeStatusOk(coach, v1Id, "APPROVED");

		// v2 criada em DRAFT -> atleta continua vendo v1
		String v2Id = JsonPath.read(
				createDietVersion(coach, v1Id, "MAINTENANCE", 2400, 175, 250, 75, "Ajuste v2")
						.getResponse().getContentAsString(),
				"$.id");
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(v1Id));

		// v2 aprovada -> v1 arquivada automaticamente; atleta vê v2
		changeStatusOk(coach, v2Id, "IN_REVIEW");
		changeStatusOk(coach, v2Id, "APPROVED");
		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(v2Id));

		// v3 criada e aprovada -> v2 arquivada automaticamente; atleta vê v3
		String v3Id = JsonPath.read(
				createDietVersion(coach, v2Id, "BULKING", 2800, 195, 320, 82, "Ajuste v3")
						.getResponse().getContentAsString(),
				"$.id");
		changeStatusOk(coach, v3Id, "IN_REVIEW");
		changeStatusOk(coach, v3Id, "APPROVED");

		mockMvc.perform(get("/api/v1/diets").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(v3Id))
				.andExpect(jsonPath("$.version").value(3))
				.andExpect(jsonPath("$.status").value("APPROVED"));

		// Histórico do atleta mostra v1 ARCHIVED, v2 ARCHIVED e v3 APPROVED
		mockMvc.perform(get("/api/v1/diets/history").param("athleteId", athleteId)
						.header("Authorization", bearer(athleteJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[?(@.id == '" + v1Id + "')].status").value("ARCHIVED"))
				.andExpect(jsonPath("$[?(@.id == '" + v2Id + "')].status").value("ARCHIVED"))
				.andExpect(jsonPath("$[?(@.id == '" + v3Id + "')].status").value("APPROVED"));
	}

	// ---- Critério 4: Histórico de alterações (quem/quando/motivo + AuditLog append-only) ----

	@Test
	void registraHistoricoDeAuditoriaAppendOnlyComQuemQuandoMotivoENaoPoluiEmFalhas() throws Exception {
		String coachEmail = uniqueEmail("coach-audit");
		String coachA = registerCoach(mockMvc, coachEmail);
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-other"));
		String athleteId = registerAthlete(mockMvc, coachA);
		String athleteJwt = athleteToken(athleteId);

		// 1) Cria v1 -> grava DIET_CREATED
		MvcResult v1Res = createDietV1(coachA, athleteId, "CUTTING", 2000, 160, 180, 65);
		String v1Body = v1Res.getResponse().getContentAsString();
		String v1Id = JsonPath.read(v1Body, "$.id");
		String coachUserId = JsonPath.read(v1Body, "$.createdBy");

		List<AuditService.AuditEntry> afterCreate = auditService.entriesByAthlete(UUID.fromString(athleteId));
		AuditService.AuditEntry createdEntry = afterCreate.stream()
				.filter(e -> "DIET_CREATED".equals(e.eventType()) && v1Id.equals(e.aggregateId().toString()))
				.findFirst()
				.orElseThrow();
		assertThat(createdEntry.aggregateType()).isEqualTo("Diet");
		assertThat(createdEntry.actorId().toString()).isEqualTo(coachUserId);
		assertThat(createdEntry.actorName()).isEqualTo("Coach Teste");
		assertThat(createdEntry.actorEmail()).isEqualTo(coachEmail);
		assertThat(createdEntry.occurredAt()).isNotNull();
		assertThat(createdEntry.data()).contains("CUTTING").contains("\"version\":1");

		int countAfterCreate = afterCreate.size();

		// 2) Transiciona v1 DRAFT -> IN_REVIEW -> APPROVED
		changeStatusOk(coachA, v1Id, "IN_REVIEW");
		changeStatusOk(coachA, v1Id, "APPROVED");

		List<AuditService.AuditEntry> afterApproveV1 = auditService.entriesByAthlete(UUID.fromString(athleteId));
		assertThat(afterApproveV1).hasSize(countAfterCreate + 2);
		// Append-only: registro inicial permanece intacto com mesmo id, timestamp e payload
		assertThat(afterApproveV1)
				.anySatisfy(e -> {
					assertThat(e.id()).isEqualTo(createdEntry.id());
					assertThat(e.occurredAt()).isEqualTo(createdEntry.occurredAt());
					assertThat(e.data()).isEqualTo(createdEntry.data());
				});

		// 3) Tentativas rejeitadas NÃO devem gravar registros de auditoria espúrios
		int countBeforeRejected = afterApproveV1.size();
		changeStatusExpectConflict(coachA, v1Id, "DRAFT");
		mockMvc.perform(post("/api/v1/diets/{id}/status", v1Id)
						.header("Authorization", bearer(athleteJwt))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"status\": \"ARCHIVED\" }"))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/diets/{id}/status", v1Id)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"status\": \"ARCHIVED\" }"))
				.andExpect(status().isNotFound());

		assertThat(auditService.entriesByAthlete(UUID.fromString(athleteId))).hasSize(countBeforeRejected);

		// 4) Cria v2 com motivo explícito -> grava DIET_VERSIONED com quem/quando/motivo
		String reasonV2 = "Ajuste após avaliação de dobras";
		String v2Id = JsonPath.read(
				createDietVersion(coachA, v1Id, "MAINTENANCE", 2400, 175, 250, 75, reasonV2)
						.getResponse().getContentAsString(),
				"$.id");

		// 5) Aprova v2 -> grava DIET_STATUS_CHANGED (IN_REVIEW, APPROVED para v2 e ARCHIVED supersededBy v2 para v1)
		changeStatusOk(coachA, v2Id, "IN_REVIEW");
		changeStatusOk(coachA, v2Id, "APPROVED");

		// 6) Cria v3 com motivo explícito -> grava DIET_VERSIONED
		String reasonV3 = "Pico de carboidratos pré-competição";
		String v3Id = JsonPath.read(
				createDietVersion(coachA, v2Id, "BULKING", 2800, 195, 320, 82, reasonV3)
						.getResponse().getContentAsString(),
				"$.id");

		// Verifica via endpoint HTTP /api/v1/athletes/{id}/history (quem, quando, motivo)
		MvcResult historyRes = mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteId)
						.header("Authorization", bearer(coachA)))
				.andExpect(status().isOk())
				.andReturn();
		List<Map<String, Object>> history = JsonPath.read(historyRes.getResponse().getContentAsString(), "$");

		// Deve conter todos os eventos de dieta em ordem append-only (7 eventos de dieta):
		// DIET_CREATED(v1), STATUS(v1->IN_REVIEW), STATUS(v1->APPROVED),
		// DIET_VERSIONED(v2), STATUS(v2->IN_REVIEW), STATUS(v2->APPROVED), STATUS(v1->ARCHIVED superseded),
		// DIET_VERSIONED(v3) = 8 eventos de dieta
		List<Map<String, Object>> dietEntries = history.stream()
				.filter(e -> "Diet".equals(e.get("aggregateType")))
				.toList();
		assertThat(dietEntries).hasSize(8);

		// Todos os registros têm quem (actorId, actorName, actorEmail) e quando (occurredAt)
		assertThat(dietEntries).allSatisfy(entry -> {
			assertThat(entry.get("actorId")).isEqualTo(coachUserId);
			assertThat(entry.get("actorName")).isEqualTo("Coach Teste");
			assertThat(entry.get("actorEmail")).isEqualTo(coachEmail);
			assertThat(entry.get("occurredAt")).isNotNull();
		});

		// Confirma motivos e encadeamento gravados nos registros DIET_VERSIONED
		assertThat(dietEntries).anySatisfy(entry -> {
			assertThat(entry.get("eventType")).isEqualTo("DIET_VERSIONED");
			assertThat(entry.get("aggregateId")).isEqualTo(v2Id);
			assertThat((String) entry.get("data"))
					.contains("\"version\":2")
					.contains(v1Id)
					.contains(reasonV2);
		});
		assertThat(dietEntries).anySatisfy(entry -> {
			assertThat(entry.get("eventType")).isEqualTo("DIET_VERSIONED");
			assertThat(entry.get("aggregateId")).isEqualTo(v3Id);
			assertThat((String) entry.get("data"))
					.contains("\"version\":3")
					.contains(v2Id)
					.contains(reasonV3);
		});

		// Confirma registro de arquivamento automático da v1 com supersededBy = v2
		assertThat(dietEntries).anySatisfy(entry -> {
			assertThat(entry.get("eventType")).isEqualTo("DIET_STATUS_CHANGED");
			assertThat(entry.get("aggregateId")).isEqualTo(v1Id);
			assertThat((String) entry.get("data"))
					.contains("\"from\":\"APPROVED\"")
					.contains("\"to\":\"ARCHIVED\"")
					.contains(v2Id);
		});

		// Confirma registros por agregado diretamente no AuditService (append-only)
		List<AuditLog> v1Logs = auditService.findByAggregate(UUID.fromString(v1Id));
		assertThat(v1Logs).hasSize(4); // DIET_CREATED, IN_REVIEW, APPROVED, ARCHIVED (superseded)
		List<AuditLog> v2Logs = auditService.findByAggregate(UUID.fromString(v2Id));
		assertThat(v2Logs).hasSize(3); // DIET_VERSIONED, IN_REVIEW, APPROVED
		List<AuditLog> v3Logs = auditService.findByAggregate(UUID.fromString(v3Id));
		assertThat(v3Logs).hasSize(1); // DIET_VERSIONED
	}
}
