package com.fitness.procoach.training.interfaces.rest;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerAthlete;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.nullValue;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * T-041 (QA) — Testes de treino e biblioteca no nível da API REST, com JWT real
 * (o coachId é sempre resolvido server-side a partir do subject):
 *
 * <ul>
 * <li>US-018: o treino é obrigatoriamente vinculado a uma periodização e ao plano;
 * o cronograma completo é consultável por periodização e por atleta.</li>
 * <li>US-019: séries/reps/carga/intensidade/descanso configuráveis, valores
 * numéricos positivos e reordenação dos exercícios.</li>
 * <li>US-021: exercício personalizado do coach — fora da biblioteca, salvo no
 * perfil do coach, com os mesmos campos obrigatórios.</li>
 * <li>Fluxo de status do treino: transições inválidas bloqueadas (409) e edição
 * bloqueada quando finalizado.</li>
 * <li>Versionamento e auditoria: nova versão do plano encadeada (v1→v2, a v1
 * permanece intacta — nunca sobrescrita) e eventos registrados no histórico do
 * atleta (append-only).</li>
 * </ul>
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class TrainingWorkflowApiIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	// ---- helpers ----

	private String id(MvcResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private String createPeriodization(String coach, String athleteId) throws Exception {
		return id(mockMvc.perform(post("/api/v1/training/periodizations")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "athleteId": "%s", "name": "Macrociclo", "startDate": "2026-09-07", "endDate": "2026-11-29" }
						""".formatted(athleteId)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	private String createPlan(String coach, String athleteId, String periodizationId) throws Exception {
		return id(mockMvc.perform(post("/api/v1/training/plans")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"athleteId\": \"%s\", \"periodizationId\": \"%s\", \"name\": \"Plano de hipertrofia\" }"
						.formatted(athleteId, periodizationId)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	private String createTraining(String coach, String athleteId, String periodizationId, String planId)
			throws Exception {
		return id(mockMvc.perform(post("/api/v1/training/trainings")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "periodizationId": "%s", "planId": "%s", "athleteId": "%s", "name": "Treino A - Peito",
						  "weekNumber": 2, "dayOfWeek": 3 }
						""".formatted(periodizationId, planId, athleteId)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	private String createLibraryExercise(String coach, String name) throws Exception {
		return id(mockMvc.perform(post("/api/v1/library/exercises")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "name": "%s", "muscleGroups": ["PEITO", "TRICEPS"], "equipment": "BARRA_LIVRE",
						  "execution": "Desça a barra até o peito e empurre.", "commonErrors": ["Arquear a lombar"],
						  "progressions": ["Aumentar carga"], "regressions": ["Reduzir carga"],
						  "contraindications": [], "references": [] }
						""".formatted(name)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	/** Adiciona um exercício da biblioteca e devolve o id da prescrição criada. */
	private String addLibraryExercise(String coach, String trainingId, String exerciseId, int orderIndex)
			throws Exception {
		MvcResult result = mockMvc
			.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseId": "%s", "exerciseName": "Supino reto com barra", "customExercise": false,
						  "orderIndex": %d, "sets": 4, "repetitions": 10, "load": 60.0,
						  "intensityType": "RPE", "intensityValue": 8.0, "restSeconds": 90,
						  "notes": "Cadência controlada" }
						""".formatted(exerciseId, orderIndex)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.exercises[%d].id".formatted(orderIndex));
	}

	// ---- US-018: treino obrigatoriamente vinculado a periodização e plano ----

	@Test
	void treinoExigePeriodizacaoEPlanoEVinculaOsIdsCorretos() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-training"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId);
		String planId = createPlan(coach, athleteId, periodizationId);

		// Sem periodizationId: Bean Validation bloqueia (400).
		mockMvc.perform(post("/api/v1/training/trainings")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "planId": "%s", "athleteId": "%s", "name": "Treino A", "weekNumber": 1, "dayOfWeek": 1 }
						""".formatted(planId, athleteId)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.periodizationId").value("periodizationId é obrigatório"));

		// Sem planId (T-067): Bean Validation bloqueia (400).
		mockMvc.perform(post("/api/v1/training/trainings")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "periodizationId": "%s", "athleteId": "%s", "name": "Treino A", "weekNumber": 1,
						  "dayOfWeek": 1 }
						""".formatted(periodizationId, athleteId)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.planId").value("planId é obrigatório"));

		// Com periodização e plano: 201, vinculado e nascendo em rascunho.
		mockMvc.perform(post("/api/v1/training/trainings")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "periodizationId": "%s", "planId": "%s", "athleteId": "%s", "name": "Treino A",
						  "weekNumber": 1, "dayOfWeek": 1 }
						""".formatted(periodizationId, planId, athleteId)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.periodizationId").value(periodizationId))
			.andExpect(jsonPath("$.planId").value(planId))
			.andExpect(jsonPath("$.status").value("DRAFT"));
	}

	// ---- US-018 (cronograma) + US-019 (parâmetros configuráveis) ----

	@Test
	void cronogramaCompletoComPrescricaoDeTodosOsParametros() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-cronograma"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId);
		String planId = createPlan(coach, athleteId, periodizationId);
		String trainingId = createTraining(coach, athleteId, periodizationId, planId);
		String exerciseId = createLibraryExercise(coach, "Supino reto com barra");

		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseId": "%s", "exerciseName": "Supino reto com barra", "customExercise": false,
						  "orderIndex": 0, "sets": 4, "repetitions": 10, "load": 60.0,
						  "intensityType": "RPE", "intensityValue": 8.0, "restSeconds": 90,
						  "notes": "Cadência controlada na fase excêntrica." }
						""".formatted(exerciseId)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.exercises[0].exerciseId").value(exerciseId))
			.andExpect(jsonPath("$.exercises[0].exerciseName").value("Supino reto com barra"))
			.andExpect(jsonPath("$.exercises[0].customExercise").value(false))
			.andExpect(jsonPath("$.exercises[0].orderIndex").value(0))
			.andExpect(jsonPath("$.exercises[0].sets").value(4))
			.andExpect(jsonPath("$.exercises[0].repetitions").value(10))
			.andExpect(jsonPath("$.exercises[0].load").value(60.0))
			.andExpect(jsonPath("$.exercises[0].intensityType").value("RPE"))
			.andExpect(jsonPath("$.exercises[0].intensityValue").value(8.0))
			.andExpect(jsonPath("$.exercises[0].restSeconds").value(90))
			.andExpect(jsonPath("$.exercises[0].notes").value("Cadência controlada na fase excêntrica."));

		// Cronograma completo: consulta por periodização...
		mockMvc.perform(get("/api/v1/training/trainings/periodization/{id}", periodizationId)
				.header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value(trainingId))
			.andExpect(jsonPath("$[0].periodizationId").value(periodizationId))
			.andExpect(jsonPath("$[0].planId").value(planId))
			.andExpect(jsonPath("$[0].weekNumber").value(2))
			.andExpect(jsonPath("$[0].dayOfWeek").value(3))
			.andExpect(jsonPath("$[0].exercises[0].exerciseId").value(exerciseId));

		// ...e por atleta (visão consolidada do cronograma).
		mockMvc.perform(get("/api/v1/training/trainings/athlete/{id}", athleteId)
				.header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(trainingId));
	}

	// ---- US-019: valores numéricos devem ser positivos ----

	@Test
	void prescricaoRejeitaValoresNaoPositivos() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-positivos"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId);
		String planId = createPlan(coach, athleteId, periodizationId);
		String trainingId = createTraining(coach, athleteId, periodizationId, planId);

		String[][] invalidos = { { "sets", "0" }, { "repetitions", "-2" },
				{ "intensityValue", "-1" }, { "restSeconds", "0" } };
		for (String[] campo : invalidos) {
			mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
					.header("Authorization", bearer(coach))
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{ "exerciseId": "3a4b5c6d-7e8f-4a9b-0c1d-2e3f4a5b6c7d", "exerciseName": "Supino reto",
							  "customExercise": false, "orderIndex": 0, "sets": 3, "repetitions": 10, "load": 50.0,
							  "intensityType": "RPE", "intensityValue": 7.0, "restSeconds": 60, "%s": %s }
							""".formatted(campo[0], campo[1])))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value(containsString("positive number")));
		}

		// T-113: load = 0 é válido (peso corporal), mas carga negativa continua rejeitada com 400.
		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseId": "3a4b5c6d-7e8f-4a9b-0c1d-2e3f4a5b6c7d", "exerciseName": "Supino reto",
						  "customExercise": false, "orderIndex": 0, "sets": 3, "repetitions": 10, "load": -5.0,
						  "intensityType": "RPE", "intensityValue": 7.0, "restSeconds": 60 }
						"""))
			.andExpect(status().isBadRequest());
	}

	// ---- US-019: reordenar exercícios no treino ----

	@Test
	void reordenaExerciciosDoTreino() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-reorder"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId);
		String planId = createPlan(coach, athleteId, periodizationId);
		String trainingId = createTraining(coach, athleteId, periodizationId, planId);
		String exerciseId = createLibraryExercise(coach, "Supino reto com barra");
		String primeiro = addLibraryExercise(coach, trainingId, exerciseId, 0);
		String segundo = addLibraryExercise(coach, trainingId, exerciseId, 1);

		// Lista vazia é rejeitada (Bean Validation).
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/reorder", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"orderedPrescriptionIds\": [] }"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.orderedPrescriptionIds").exists());

		// Troca a ordem de execução: B passa a vir primeiro.
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/reorder", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"orderedPrescriptionIds\": [\"%s\", \"%s\"] }".formatted(segundo, primeiro)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.exercises[0].id").value(segundo))
			.andExpect(jsonPath("$.exercises[0].orderIndex").value(0))
			.andExpect(jsonPath("$.exercises[1].id").value(primeiro))
			.andExpect(jsonPath("$.exercises[1].orderIndex").value(1));
	}

	// ---- US-021: exercício personalizado do coach ----

	@Test
	void exercicioPersonalizadoFicaNoPerfilDoCoachEForaDaBiblioteca() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-custom"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId);
		String planId = createPlan(coach, athleteId, periodizationId);
		String trainingId = createTraining(coach, athleteId, periodizationId, planId);

		// AC1: coach adiciona exercício que não existe na biblioteca.
		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "Rosca personalizada do coach", "customExercise": true,
						  "orderIndex": 0, "sets": 3, "repetitions": 12, "load": 20.0,
						  "intensityType": "RPE", "intensityValue": 8.0, "restSeconds": 60 }
						""".formatted()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.exercises[0].customExercise").value(true))
			.andExpect(jsonPath("$.exercises[0].exerciseId").value(nullValue()))
			.andExpect(jsonPath("$.exercises[0].exerciseName").value("Rosca personalizada do coach"));

		// AC2: mesmos campos obrigatórios — nome em branco é rejeitado.
		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": " ", "customExercise": true, "orderIndex": 1, "sets": 3,
						  "repetitions": 12, "load": 20.0, "intensityType": "RPE", "intensityValue": 8.0,
						  "restSeconds": 60 }
						""".formatted()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value(containsString("exerciseName must not be blank")));

		// AC3: personalizado fica no perfil do coach — não entra na biblioteca.
		mockMvc.perform(get("/api/v1/library/exercises")
				.header("Authorization", bearer(coach))
				.param("name", "Rosca personalizada"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
	}

	// ---- fluxo de status do treino (Rascunho → Em Revisão → Ativo → Finalizado) ----

	@Test
	void fluxoDeStatusDoTreinoBloqueiaTransicoesInvalidasEEdicaoFinalizada() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-status"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId);
		String planId = createPlan(coach, athleteId, periodizationId);
		String trainingId = createTraining(coach, athleteId, periodizationId, planId);

		// Transição inválida: DRAFT → ACTIVE é bloqueada (409).
		mockMvc.perform(post("/api/v1/training/trainings/{id}/transition", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"ACTIVE\" }"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").isNotEmpty());

		// Fluxo válido completo: DRAFT → IN_REVIEW → ACTIVE → FINISHED.
		mockMvc.perform(post("/api/v1/training/trainings/{id}/transition", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"IN_REVIEW\" }"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("IN_REVIEW"));
		mockMvc.perform(post("/api/v1/training/trainings/{id}/transition", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"ACTIVE\" }"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ACTIVE"));
		mockMvc.perform(post("/api/v1/training/trainings/{id}/transition", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"FINISHED\" }"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("FINISHED"));

		// De FINALIZADO nenhuma transição é permitida...
		mockMvc.perform(post("/api/v1/training/trainings/{id}/transition", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"ACTIVE\" }"))
			.andExpect(status().isConflict());

		// ...e o treino finalizado não aceita mais edições (409).
		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "Rosca direta", "customExercise": true, "orderIndex": 1, "sets": 3,
						  "repetitions": 12, "load": 20.0, "intensityType": "RPE", "intensityValue": 8.0,
						  "restSeconds": 60 }
						""".formatted()))
			.andExpect(status().isConflict());
	}

	// ---- versionamento do plano + auditoria (prioridade do AGENTS.md) ----

	@Test
	void novaVersaoDoPlanoEncadeiaEV1PermaneceIntactaComAuditoriaCompleta() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-versao"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId);
		String planId = createPlan(coach, athleteId, periodizationId);
		String trainingId = createTraining(coach, athleteId, periodizationId, planId);
		String exerciseId = createLibraryExercise(coach, "Supino reto com barra");
		String primeiro = addLibraryExercise(coach, trainingId, exerciseId, 0);
		String segundo = addLibraryExercise(coach, trainingId, exerciseId, 1);

		// Reordenação e mudança de status do treino também devem ficar no histórico.
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/reorder", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"orderedPrescriptionIds\": [\"%s\", \"%s\"] }".formatted(segundo, primeiro)))
			.andExpect(status().isOk());
		mockMvc.perform(post("/api/v1/training/trainings/{id}/transition", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"IN_REVIEW\" }"))
			.andExpect(status().isOk());

		// Nova versão do plano: encadeada (v2 → previousVersionId = v1), nunca sobrescreve.
		MvcResult result = mockMvc
			.perform(post("/api/v1/training/plans/{id}/versions", planId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "newName": "Plano de hipertrofia - Bloco 1 (ajustado)",
						  "newDescription": "Ajuste de volume após 4 semanas." }
						"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.previousVersionId").value(planId))
			.andExpect(jsonPath("$.name").value("Plano de hipertrofia - Bloco 1 (ajustado)"))
			.andReturn();
		String v2Id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");

		// A v1 permanece legível e intacta (somente leitura).
		mockMvc.perform(get("/api/v1/training/plans/{id}", planId).header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.name").value("Plano de hipertrofia"))
			.andExpect(jsonPath("$.previousVersionId").value(nullValue()));

		// A trilha de auditoria do atleta registra todo o fluxo (append-only).
		mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteId).header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].eventType")
				.value(hasItems("TRAINING_PLAN_CREATED", "TRAINING_CREATED", "TRAINING_EXERCISE_ADDED",
						"TRAINING_EXERCISES_REORDERED", "TRAINING_STATUS_CHANGED", "TRAINING_PLAN_VERSIONED")));

		// Cada versão na cadeia tem id próprio — a v2 não é a v1 sobrescrita.
		String v1Id = JsonPath.read(mockMvc
			.perform(get("/api/v1/training/plans/{id}", planId).header("Authorization", bearer(coach)))
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id");
		org.junit.jupiter.api.Assertions.assertNotEquals(v1Id, v2Id);
	}

}
