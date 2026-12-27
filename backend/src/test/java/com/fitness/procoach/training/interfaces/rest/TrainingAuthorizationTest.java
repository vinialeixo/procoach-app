package com.fitness.procoach.training.interfaces.rest;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerAthlete;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Testes de autorização do módulo training (T-058 item 2): um coach autenticado
 * NÃO consegue gravar/lê periodização (e derivados) de atleta de outro coach,
 * mesmo forçando coachId no payload. Usa token JWT real.
 *
 * <p>Item 3 da revisão T-058: anti-IDOR nos endpoints por {@code {id}} — o
 * Coach B consultando/alterando recurso (assessment/diet/periodização/plano/
 * treino) do Coach A pelo id do recurso recebe 404 Not Found uniforme (mesmo
 * status de recurso inexistente, sem vazar a existência).</p>
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TrainingAuthorizationTest {

	@Autowired
	private MockMvc mockMvc;

	private String periodizationJson(String athleteId) {
		return """
				{
				  "athleteId": "%s",
				  "name": "Macrociclo 2026",
				  "description": "12 semanas de hipertrofia",
				  "startDate": "2026-09-07",
				  "endDate": "2026-11-29"
				}
				""".formatted(athleteId);
	}

	private String planJson(String athleteId, String periodizationId) {
		return """
				{
				  "athleteId": "%s",
				  "periodizationId": "%s",
				  "name": "Plano de Hipertrofia - Bloco 1",
				  "description": "Foco em hipertrofia de membros superiores, 4x/semana."
				}
				""".formatted(athleteId, periodizationId);
	}

	private String trainingJson(String athleteId, String periodizationId, String planId) {
		return """
				{
				  "periodizationId": "%s",
				  "planId": "%s",
				  "athleteId": "%s",
				  "name": "Treino A - Peito e Tríceps",
				  "description": "Ênfase em força",
				  "weekNumber": 1,
				  "dayOfWeek": 1
				}
				""".formatted(periodizationId, planId, athleteId);
	}

	private String exerciseJson() {
		return """
				{
				  "exerciseName": "Supino reto com barra",
				  "customExercise": true,
				  "orderIndex": 1,
				  "sets": 4,
				  "repetitions": 10,
				  "load": 60.0,
				  "intensityType": "RPE",
				  "intensityValue": 8.0,
				  "restSeconds": 90,
				  "notes": "Cadência controlada"
				}
				""";
	}

	// ---- helpers de criação (retornam o id do recurso criado) ----

	private String createPeriodization(String token, String athleteId) throws Exception {
		MvcResult created = mockMvc.perform(post("/api/v1/training/periodizations")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(periodizationJson(athleteId)))
				.andExpect(status().isCreated())
				.andReturn();
		return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
	}

	private String createPlan(String token, String athleteId, String periodizationId) throws Exception {
		MvcResult created = mockMvc.perform(post("/api/v1/training/plans")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(planJson(athleteId, periodizationId)))
				.andExpect(status().isCreated())
				.andReturn();
		return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
	}

	private String createTraining(String token, String athleteId, String periodizationId) throws Exception {
		return createTraining(token, athleteId, periodizationId, createPlan(token, athleteId, periodizationId));
	}

	private String createTraining(String token, String athleteId, String periodizationId, String planId)
			throws Exception {
		MvcResult created = mockMvc.perform(post("/api/v1/training/trainings")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content(trainingJson(athleteId, periodizationId, planId)))
				.andExpect(status().isCreated())
				.andReturn();
		return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
	}

	@Test
	void coachCriaPeriodizacaoParaProprioAtleta() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coachToken);

		mockMvc.perform(post("/api/v1/training/periodizations")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content(periodizationJson(athleteId)))
				.andExpect(status().isCreated());
	}

	@Test
	void coachNaoGravaPeriodizacaoParaAtletaDeOutroCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);

		// Coach B tenta criar periodização para um atleta do coach A -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(post("/api/v1/training/periodizations")
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(periodizationJson(athleteOfA)))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoLePeriodizacaoDeAtletaDeOutroCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);

		// Coach B tenta ler as periodizações de um atleta do coach A -> 403 (guard valida posse via SpEL).
		mockMvc.perform(get("/api/v1/training/periodizations/athlete/{athleteId}", athleteOfA)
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
		String forged = periodizationJson(athleteOfA)
				.replace("{", "{\"coachId\": \"%s\",".formatted(java.util.UUID.randomUUID().toString()));
		mockMvc.perform(post("/api/v1/training/periodizations")
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(forged))
				.andExpect(status().isNotFound());
	}

	// ---- T-058 item 3 (revisão): anti-IDOR em endpoints por {id} ----

	@Test
	void coachLePeriodizacaoDoProprioAtletaPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);

		// Coach A lê a própria periodização pelo id -> 200.
		mockMvc.perform(get("/api/v1/training/periodizations/{id}", periodizationId)
						.header("Authorization", bearer(coachA)))
				.andExpect(status().isOk());
	}

	@Test
	void coachNaoLePeriodizacaoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);

		// Coach B consulta a periodização do atleta do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(get("/api/v1/training/periodizations/{id}", periodizationId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoLePlanoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String planId = createPlan(coachA, athleteOfA, periodizationId);

		// Coach B consulta o plano do atleta do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(get("/api/v1/training/plans/{id}", planId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoCriaVersaoDePlanoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String planId = createPlan(coachA, athleteOfA, periodizationId);

		// Coach B tenta criar versão do plano do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(post("/api/v1/training/plans/{id}/versions", planId)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "newName": "Bloco 2",
								  "newDescription": "Foco em força"
								}
								"""))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoTransicionaPlanoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String planId = createPlan(coachA, athleteOfA, periodizationId);

		// Coach B tenta transicionar o plano do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(post("/api/v1/training/plans/{id}/transition", planId)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "targetStatus": "IN_REVIEW"
								}
								"""))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoRemovePlanoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String planId = createPlan(coachA, athleteOfA, periodizationId);

		// Coach B tenta remover o plano do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(delete("/api/v1/training/plans/{id}", planId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoLeTreinoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String trainingId = createTraining(coachA, athleteOfA, periodizationId);

		// Coach B consulta o treino do atleta do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(get("/api/v1/training/trainings/{id}", trainingId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoListaTreinosDePeriodizacaoDeOutroCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		createTraining(coachA, athleteOfA, periodizationId);

		// Coach B lista os treinos da periodização do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(get("/api/v1/training/trainings/periodization/{periodizationId}", periodizationId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoAdicionaExercicioEmTreinoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String trainingId = createTraining(coachA, athleteOfA, periodizationId);

		// Coach B tenta prescrever exercício no treino do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(exerciseJson()))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoReordenaExerciciosDeTreinoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String trainingId = createTraining(coachA, athleteOfA, periodizationId);

		// Coach B tenta reordenar os exercícios do treino do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/reorder", trainingId)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "orderedPrescriptionIds": ["%s"]
								}
								""".formatted(java.util.UUID.randomUUID())))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoTransicionaTreinoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String trainingId = createTraining(coachA, athleteOfA, periodizationId);

		// Coach B tenta transicionar o treino do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(post("/api/v1/training/trainings/{id}/transition", trainingId)
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "targetStatus": "IN_REVIEW"
								}
								"""))
				.andExpect(status().isNotFound());
	}

	@Test
	void coachNaoRemoveTreinoDeOutroCoachPorId() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteOfA);
		String trainingId = createTraining(coachA, athleteOfA, periodizationId);

		// Coach B tenta remover o treino do coach A pelo id -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(delete("/api/v1/training/trainings/{id}", trainingId)
						.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());
	}

	// ---- revisão de código, lote 1 ----

	@Test
	void coachNaoVinculaTreinoAPeriodizacaoDeOutroCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("coach-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("coach-b"));
		String athleteOfA = registerAthlete(mockMvc, coachA);
		String athleteOfB = registerAthlete(mockMvc, coachB);
		String periodizationOfA = createPeriodization(coachA, athleteOfA);

		String planOfB = createPlan(coachB, athleteOfB, createPeriodization(coachB, athleteOfB));

		// Coach B usa o próprio atleta e o próprio plano, mas a periodização do coach A -> 404 (service valida posse, não vaza existência).
		mockMvc.perform(post("/api/v1/training/trainings")
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(trainingJson(athleteOfB, periodizationOfA, planOfB)))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/v1/training/plans")
						.header("Authorization", bearer(coachB))
						.contentType(MediaType.APPLICATION_JSON)
						.content(planJson(athleteOfB, periodizationOfA)))
				.andExpect(status().isNotFound());
	}

	@Test
	void treinoInexistenteRetorna404eNao400() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));

		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", java.util.UUID.randomUUID())
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content(exerciseJson()))
				.andExpect(status().isNotFound());
	}

	@Test
	void corpoSemCamposObrigatoriosRetorna400() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));

		mockMvc.perform(post("/api/v1/training/periodizations")
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest());
	}

	// ---- visão do atleta: só o que o coach liberou ----

	@Autowired
	private com.fitness.procoach.security.application.AuthService authService;

	private String athleteToken(String athleteId) {
		return authService.registerAthleteCredential(uniqueEmail("atleta"), "senha-Forte-123",
				java.util.UUID.fromString(athleteId)).tokens().accessToken();
	}

	private void transition(String coach, String path, String id, String target) throws Exception {
		mockMvc.perform(post(path + "/{id}/transition", id)
						.header("Authorization", bearer(coach))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"targetStatus\": \"%s\" }".formatted(target)))
				.andExpect(status().isOk());
	}

	private void activate(String coach, String path, String id) throws Exception {
		transition(coach, path, id, "IN_REVIEW");
		transition(coach, path, id, "ACTIVE");
	}

	@Test
	void atletaSoVeOPlanoDepoisQueOCoachAtiva() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteToken = athleteToken(athleteId);
		String planId = createPlan(coach, athleteId, createPeriodization(coach, athleteId));

		// Rascunho: o coach vê, o atleta não.
		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteId).header("Authorization", bearer(coach)))
				.andExpect(jsonPath("$.length()").value(1));
		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isEmpty());
		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}/latest", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(status().isNotFound());

		activate(coach, "/api/v1/training/plans", planId);

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(jsonPath("$.length()").value(1));
		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}/latest", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(planId));
	}

	@Test
	void planoRemovidoDeixaDeAparecerParaCoachEAtleta() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteToken = athleteToken(athleteId);
		String planId = createPlan(coach, athleteId, createPeriodization(coach, athleteId));
		activate(coach, "/api/v1/training/plans", planId);

		mockMvc.perform(delete("/api/v1/training/plans/{id}", planId).header("Authorization", bearer(coach)))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteId).header("Authorization", bearer(coach)))
				.andExpect(jsonPath("$").isEmpty());
		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(jsonPath("$").isEmpty());
	}

	@Test
	void atletaSoVeTreinoAtivo() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athleteToken = athleteToken(athleteId);
		String trainingId = createTraining(coach, athleteId, createPeriodization(coach, athleteId));

		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteId)
						.header("Authorization", bearer(coach)))
				.andExpect(jsonPath("$.length()").value(1));
		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(jsonPath("$").isEmpty());

		activate(coach, "/api/v1/training/trainings", trainingId);

		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteId)
						.header("Authorization", bearer(athleteToken)))
				.andExpect(jsonPath("$.length()").value(1));
	}
}
