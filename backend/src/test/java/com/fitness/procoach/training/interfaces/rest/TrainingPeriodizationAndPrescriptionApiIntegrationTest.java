package com.fitness.procoach.training.interfaces.rest;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerAthlete;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * T-041 (Issue #75) — Testes complementares de periodização, plano de treino
 * (versionamento imutável, transições, geração semanal e volume) e prescrições
 * em sessões (edição, remoção, reordenação, prescrição avançada, blocos de
 * atividade e validações).
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class TrainingPeriodizationAndPrescriptionApiIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	// ---- helpers ----

	private String id(MvcResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private String createPeriodization(String coach, String athleteId, String startDate, String endDate)
			throws Exception {
		return id(mockMvc.perform(post("/api/v1/training/periodizations")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "athleteId": "%s", "name": "Macrociclo 2026", "description": "Bloco principal",
						  "startDate": "%s", "endDate": "%s" }
						""".formatted(athleteId, startDate, endDate)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	private String createPlan(String coach, String athleteId, String periodizationId, String name) throws Exception {
		return id(mockMvc.perform(post("/api/v1/training/plans")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "athleteId": "%s", "periodizationId": "%s", "name": "%s", "description": "Descrição inicial" }
						""".formatted(athleteId, periodizationId, name)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	private String createTraining(String coach, String athleteId, String periodizationId, String planId, String name,
			int weekNumber, int dayOfWeek, boolean template) throws Exception {
		return id(mockMvc.perform(post("/api/v1/training/trainings")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "periodizationId": "%s", "planId": "%s", "athleteId": "%s", "name": "%s",
						  "weekNumber": %d, "dayOfWeek": %d, "template": %s }
						""".formatted(periodizationId, planId, athleteId, name, weekNumber, dayOfWeek, template)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	private String createLibraryExercise(String coach, String name, String muscleGroupsJson) throws Exception {
		return id(mockMvc.perform(post("/api/v1/library/exercises")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "name": "%s", "muscleGroups": %s, "equipment": "BARRA_LIVRE",
						  "execution": "Execução controlada.", "commonErrors": [], "progressions": [],
						  "regressions": [], "contraindications": [], "references": [] }
						""".formatted(name, muscleGroupsJson)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	private String addPrescription(String coach, String trainingId, String exerciseId, String exerciseName,
			boolean custom, int orderIndex, int sets) throws Exception {
		String exIdField = exerciseId == null ? "null" : "\"" + exerciseId + "\"";
		MvcResult res = mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseId": %s, "exerciseName": "%s", "customExercise": %s, "orderIndex": %d,
						  "sets": %d, "repetitions": 10, "load": 50.0, "intensityType": "RPE",
						  "intensityValue": 8.0, "restSeconds": 90 }
						""".formatted(exIdField, exerciseName, custom, orderIndex, sets)))
			.andExpect(status().isOk())
			.andReturn();
		int lastIdx = ((Number) JsonPath.read(res.getResponse().getContentAsString(), "$.exercises.length()")).intValue() - 1;
		return JsonPath.read(res.getResponse().getContentAsString(), "$.exercises[%d].id".formatted(lastIdx));
	}

	private void transition(String coach, String basePath, String resourceId, String targetStatus) throws Exception {
		mockMvc.perform(post(basePath + "/{id}/transition", resourceId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"%s\" }".formatted(targetStatus)))
			.andExpect(status().isOk());
	}

	// ---- Critério 2: Periodização (validação de datas, esquema semanal e isolamento) ----

	@Test
	void periodizacaoRejeitaDataFinalAnteriorAInicialEListaPorAtleta() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-per-dates"));
		String athleteId = registerAthlete(mockMvc, coach);

		mockMvc.perform(post("/api/v1/training/periodizations")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "athleteId": "%s", "name": "Macrociclo inválido",
						  "startDate": "2026-12-01", "endDate": "2026-09-01" }
						""".formatted(athleteId)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value(containsString("endDate must not be before startDate")));

		String periodizationId = createPeriodization(coach, athleteId, "2026-09-07", "2026-11-29");

		mockMvc.perform(get("/api/v1/training/periodizations/athlete/{id}", athleteId)
				.header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(periodizationId))
			.andExpect(jsonPath("$[0].status").value("DRAFT"));
	}

	@Test
	void esquemaSemanalDaPeriodizacaoPersisteMicrociclosEWeeklySplitEValidaDuplicatas() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("t041-sched-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("t041-sched-b"));
		String athleteId = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteId, "2026-09-07", "2026-10-04");

		// Atualiza microciclos e divisão semanal com sucesso.
		mockMvc.perform(put("/api/v1/training/periodizations/{id}/schedule", periodizationId)
				.header("Authorization", bearer(coachA))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "microcycles": [
						    { "weekNumber": 1, "type": "BASE", "notes": "Adaptação" },
						    { "weekNumber": 2, "type": "SHOCK", "notes": "Sobrecarga" },
						    { "weekNumber": 3, "type": "DELOAD", "notes": "Recuperação" }
						  ],
						  "weeklySplits": [
						    { "dayOfWeek": 1, "label": "Treino A - Inferiores", "muscleGroups": ["QUADRICEPS", "GLUTEO_MAXIMO"], "restDay": false },
						    { "dayOfWeek": 3, "label": "Treino B - Superiores", "muscleGroups": ["PEITO", "COSTAS"], "restDay": false },
						    { "dayOfWeek": 7, "label": "Descanso", "muscleGroups": [], "restDay": true }
						  ]
						}
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.microcycles.length()").value(3))
			.andExpect(jsonPath("$.microcycles[0].type").value("BASE"))
			.andExpect(jsonPath("$.microcycles[1].type").value("SHOCK"))
			.andExpect(jsonPath("$.microcycles[2].type").value("DELOAD"))
			.andExpect(jsonPath("$.weeklySplits.length()").value(3))
			.andExpect(jsonPath("$.weeklySplits[0].muscleGroups").value(hasItems("QUADRICEPS", "GLUTEO_MAXIMO")))
			.andExpect(jsonPath("$.weeklySplits[2].restDay").value(true));

		// Semana duplicada em microciclos -> 400.
		mockMvc.perform(put("/api/v1/training/periodizations/{id}/schedule", periodizationId)
				.header("Authorization", bearer(coachA))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "microcycles": [
						    { "weekNumber": 1, "type": "BASE", "notes": "A" },
						    { "weekNumber": 1, "type": "SHOCK", "notes": "B" }
						  ]
						}
						"""))
			.andExpect(status().isBadRequest());

		// Dia duplicado em weeklySplits -> 400.
		mockMvc.perform(put("/api/v1/training/periodizations/{id}/schedule", periodizationId)
				.header("Authorization", bearer(coachA))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "weeklySplits": [
						    { "dayOfWeek": 2, "label": "A", "muscleGroups": ["PEITO"], "restDay": false },
						    { "dayOfWeek": 2, "label": "B", "muscleGroups": ["COSTAS"], "restDay": false }
						  ]
						}
						"""))
			.andExpect(status().isBadRequest());

		// Isolamento multi-tenant: Coach B recebe 404 ao tentar alterar schedule do Coach A.
		mockMvc.perform(put("/api/v1/training/periodizations/{id}/schedule", periodizationId)
				.header("Authorization", bearer(coachB))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"microcycles\": [{ \"weekNumber\": 1, \"type\": \"BASE\" }] }"))
			.andExpect(status().isNotFound());
	}

	// ---- Critério 2: Cadeia de versões imutáveis do plano e transições inválidas ----

	@Test
	void cadeiaDeVersoesDoPlanoV1V2V3ETransicoesInvalidas() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-plan-chain"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId, "2026-09-07", "2026-11-29");
		String v1Id = createPlan(coach, athleteId, periodizationId, "Plano v1");

		// Transição inválida: DRAFT -> ACTIVE é bloqueada (409).
		mockMvc.perform(post("/api/v1/training/plans/{id}/transition", v1Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"ACTIVE\" }"))
			.andExpect(status().isConflict());

		// Encadeia v1 -> v2 -> v3.
		String v2Id = id(mockMvc.perform(post("/api/v1/training/plans/{id}/versions", v1Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"newName\": \"Plano v2\", \"newDescription\": \"Ajuste bloco 2\" }"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.previousVersionId").value(v1Id))
			.andReturn());

		String v3Id = id(mockMvc.perform(post("/api/v1/training/plans/{id}/versions", v2Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"newName\": \"Plano v3\", \"newDescription\": \"Ajuste bloco 3\" }"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(3))
			.andExpect(jsonPath("$.previousVersionId").value(v2Id))
			.andReturn());

		// Todas as 3 versões coexistem na listagem do atleta e latest aponta para v3.
		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}", athleteId).header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(3))
			.andExpect(jsonPath("$[*].id").value(hasItems(v1Id, v2Id, v3Id)));

		mockMvc.perform(get("/api/v1/training/plans/athlete/{id}/latest", athleteId)
				.header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(v3Id))
			.andExpect(jsonPath("$.version").value(3));

		// Finaliza v3 e valida que FINISHED -> ACTIVE é rejeitado (409).
		transition(coach, "/api/v1/training/plans", v3Id, "IN_REVIEW");
		transition(coach, "/api/v1/training/plans", v3Id, "ACTIVE");
		transition(coach, "/api/v1/training/plans", v3Id, "FINISHED");
		mockMvc.perform(post("/api/v1/training/plans/{id}/transition", v3Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"targetStatus\": \"ACTIVE\" }"))
			.andExpect(status().isConflict());

		// Soft-delete de v1 impede criar nova versão a partir dela (409 Conflict).
		mockMvc.perform(delete("/api/v1/training/plans/{id}", v1Id).header("Authorization", bearer(coach)))
			.andExpect(status().isNoContent());
		mockMvc.perform(post("/api/v1/training/plans/{id}/versions", v1Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"newName\": \"Plano após delete\" }"))
			.andExpect(status().isConflict());
	}

	// ---- Critério 2: Geração semanal (generate-weeks) e volume semanal (weekly-volume) ----

	@Test
	void geracaoDeSemanasIdempotenteECalculoDeVolumeSemanalPorGrupoMuscular() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("t041-gen-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("t041-gen-b"));
		String athleteId = registerAthlete(mockMvc, coachA);
		String periodizationId = createPeriodization(coachA, athleteId, "2026-09-07", "2026-10-04");
		String planId = createPlan(coachA, athleteId, periodizationId, "Plano com Templates");

		// Sem sessões-template, gerar semanas retorna 409 Conflict.
		mockMvc.perform(post("/api/v1/training/plans/{id}/generate-weeks", planId)
				.header("Authorization", bearer(coachA))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"fromWeek\": 1, \"toWeek\": 2 }"))
			.andExpect(status().isConflict());

		// Cria sessão-template com exercício da biblioteca (4 séries de PEITO e TRICEPS).
		String supinoId = createLibraryExercise(coachA, "Supino Volume T041", "[\"PEITO\", \"TRICEPS\"]");
		String templateA = createTraining(coachA, athleteId, periodizationId, planId, "Template A", 1, 1, true);
		addPrescription(coachA, templateA, supinoId, "Supino Volume T041", false, 0, 4);

		// Intervalo inválido (fromWeek > toWeek) -> 400.
		mockMvc.perform(post("/api/v1/training/plans/{id}/generate-weeks", planId)
				.header("Authorization", bearer(coachA))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"fromWeek\": 3, \"toWeek\": 1 }"))
			.andExpect(status().isBadRequest());

		// Gera semanas 1 e 2 -> 2 sessões geradas (201).
		mockMvc.perform(post("/api/v1/training/plans/{id}/generate-weeks", planId)
				.header("Authorization", bearer(coachA))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"fromWeek\": 1, \"toWeek\": 2 }"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[*].weekNumber").value(hasItems(1, 2)));

		// Segunda chamada para o mesmo intervalo é idempotente (0 novas sessões).
		mockMvc.perform(post("/api/v1/training/plans/{id}/generate-weeks", planId)
				.header("Authorization", bearer(coachA))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"fromWeek\": 1, \"toWeek\": 2 }"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.length()").value(0));

		// Volume semanal da semana 1 contabiliza 4 séries efetivas para PEITO e TRICEPS.
		mockMvc.perform(get("/api/v1/training/plans/{id}/weekly-volume", planId)
				.header("Authorization", bearer(coachA))
				.param("weekNumber", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.planId").value(planId))
			.andExpect(jsonPath("$.weekNumber").value(1))
			.andExpect(jsonPath("$.sessionCount").value(1))
			.andExpect(jsonPath("$.totalEffectiveSets").value(4))
			.andExpect(jsonPath("$.setsByMuscleGroup.PEITO").value(4))
			.andExpect(jsonPath("$.setsByMuscleGroup.TRICEPS").value(4));

		// Outro coach não acessa o volume semanal do plano alheio (404).
		mockMvc.perform(get("/api/v1/training/plans/{id}/weekly-volume", planId)
				.header("Authorization", bearer(coachB)))
			.andExpect(status().isNotFound());
	}

	// ---- Critério 3: Prescrição avançada, edição, remoção, reordenação e blocos de atividade ----

	@Test
	void sessaoRejeitaSemanaEDiaDaSemanaInvalidosCom400() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-sess-val"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId, "2026-09-07", "2026-11-29");
		String planId = createPlan(coach, athleteId, periodizationId, "Plano Validação");

		// weekNumber = 0 -> 400.
		mockMvc.perform(post("/api/v1/training/trainings")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "periodizationId": "%s", "planId": "%s", "athleteId": "%s", "name": "Treino A",
						  "weekNumber": 0, "dayOfWeek": 1 }
						""".formatted(periodizationId, planId, athleteId)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.weekNumber").exists());

		// dayOfWeek = 8 -> 400.
		mockMvc.perform(post("/api/v1/training/trainings")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "periodizationId": "%s", "planId": "%s", "athleteId": "%s", "name": "Treino A",
						  "weekNumber": 1, "dayOfWeek": 8 }
						""".formatted(periodizationId, planId, athleteId)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fields.dayOfWeek").exists());
	}

	@Test
	void prescricaoAvancadaEdicaoRemocaoValidacoesEBlocosDeAtividade() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-presc-full"));
		String athleteId = registerAthlete(mockMvc, coach);
		String periodizationId = createPeriodization(coach, athleteId, "2026-09-07", "2026-11-29");
		String planId = createPlan(coach, athleteId, periodizationId, "Plano Completo");
		String trainingId = createTraining(coach, athleteId, periodizationId, planId, "Treino A", 1, 1, false);

		// Prescrição com campos avançados (repsMin/repsMax, tempo, DROP_SET, PERCENT_1RM).
		MvcResult added = mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "Agachamento Livre", "customExercise": true, "orderIndex": 0,
						  "sets": 4, "repetitions": 10, "repsMin": 8, "repsMax": 12, "tempo": "3-1-1-0",
						  "technique": "DROP_SET", "load": 100.0, "intensityType": "PERCENT_1RM",
						  "intensityValue": 80.0, "restSeconds": 120, "notes": "Pausa no fundo" }
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.exercises[0].repsMin").value(8))
			.andExpect(jsonPath("$.exercises[0].repsMax").value(12))
			.andExpect(jsonPath("$.exercises[0].tempo").value("3-1-1-0"))
			.andExpect(jsonPath("$.exercises[0].technique").value("DROP_SET"))
			.andExpect(jsonPath("$.exercises[0].intensityType").value("PERCENT_1RM"))
			.andExpect(jsonPath("$.exercises[0].intensityValue").value(80.0))
			.andReturn();
		String firstPrescriptionId = JsonPath.read(added.getResponse().getContentAsString(), "$.exercises[0].id");

		// Faixa inválida (repsMin > repsMax) -> 400.
		mockMvc.perform(post("/api/v1/training/trainings/{id}/exercises", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "Leg Press", "customExercise": true, "orderIndex": 1,
						  "sets": 3, "repetitions": 10, "repsMin": 15, "repsMax": 10,
						  "load": 120.0, "intensityType": "RPE", "intensityValue": 8.0, "restSeconds": 90 }
						"""))
			.andExpect(status().isBadRequest());

		String secondPrescriptionId = addPrescription(coach, trainingId, null, "Cadeira Extensora", true, 1, 3);

		// Reordenação com lista incompleta ou ID desconhecido -> 400.
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/reorder", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"orderedPrescriptionIds\": [\"%s\"] }".formatted(firstPrescriptionId)))
			.andExpect(status().isBadRequest());
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/reorder", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"orderedPrescriptionIds\": [\"%s\", \"%s\"] }"
					.formatted(firstPrescriptionId, UUID.randomUUID())))
			.andExpect(status().isBadRequest());

		// Blocos de atividade (CARDIO por minutos e STRETCHING por segundos) + remoção + validação.
		MvcResult cardioRes = mockMvc.perform(post("/api/v1/training/trainings/{id}/activity-blocks", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "type": "CARDIO", "description": "Esteira inclinação 8%", "durationMinutes": 20, "met": 6.5, "orderIndex": 0 }
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.activityBlocks.length()").value(1))
			.andExpect(jsonPath("$.activityBlocks[0].type").value("CARDIO"))
			.andExpect(jsonPath("$.activityBlocks[0].durationSeconds").value(1200))
			.andReturn();
		String blockId = JsonPath.read(cardioRes.getResponse().getContentAsString(), "$.activityBlocks[0].id");

		// Bloco sem duração -> 400.
		mockMvc.perform(post("/api/v1/training/trainings/{id}/activity-blocks", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"type\": \"STRETCHING\", \"description\": \"Alongamento posterior\" }"))
			.andExpect(status().isBadRequest());

		// Remove bloco de atividade -> 200 com lista vazia.
		mockMvc.perform(delete("/api/v1/training/trainings/{id}/activity-blocks/{blockId}", trainingId, blockId)
				.header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.activityBlocks.length()").value(0));

		// Avança para IN_REVIEW e edita/remove prescrições: permitido em DRAFT/IN_REVIEW e registrado na auditoria.
		transition(coach, "/api/v1/training/trainings", trainingId, "IN_REVIEW");

		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/{pid}", trainingId, firstPrescriptionId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "Agachamento Livre", "sets": 5, "repetitions": 8,
						  "repsMin": 6, "repsMax": 8, "tempo": "4-1-1-0", "technique": "REST_PAUSE",
						  "load": 110.0, "intensityType": "RIR", "intensityValue": 1.0,
						  "restSeconds": 150, "notes": "Progressão de carga" }
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.exercises[0].sets").value(5))
			.andExpect(jsonPath("$.exercises[0].repetitions").value(8))
			.andExpect(jsonPath("$.exercises[0].technique").value("REST_PAUSE"))
			.andExpect(jsonPath("$.exercises[0].load").value(110.0))
			.andExpect(jsonPath("$.exercises[0].intensityType").value("RIR"))
			.andExpect(jsonPath("$.exercises[0].intensityValue").value(1.0))
			.andExpect(jsonPath("$.exercises[0].restSeconds").value(150));

		// Edição com valores inválidos -> 400.
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/{pid}", trainingId, firstPrescriptionId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "Agachamento Livre", "sets": 0, "repetitions": 8,
						  "load": 110.0, "intensityType": "RPE", "intensityValue": 8.0, "restSeconds": 90 }
						"""))
			.andExpect(status().isBadRequest());

		// Edição ou remoção de prescrição inexistente -> 404.
		UUID unknownPid = UUID.randomUUID();
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/{pid}", trainingId, unknownPid)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "X", "sets": 3, "repetitions": 10, "load": 40.0,
						  "intensityType": "RPE", "intensityValue": 7.0, "restSeconds": 60 }
						"""))
			.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/v1/training/trainings/{id}/exercises/{pid}", trainingId, unknownPid)
				.header("Authorization", bearer(coach)))
			.andExpect(status().isNotFound());

		// Remove segunda prescrição -> 200 e resta apenas a primeira.
		mockMvc.perform(delete("/api/v1/training/trainings/{id}/exercises/{pid}", trainingId, secondPrescriptionId)
				.header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.exercises.length()").value(1))
			.andExpect(jsonPath("$.exercises[0].id").value(firstPrescriptionId));

		// Auditoria registrou edição e remoção de prescrição.
		mockMvc.perform(get("/api/v1/athletes/{id}/history", athleteId).header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].eventType")
				.value(hasItems("TRAINING_EXERCISE_UPDATED", "TRAINING_EXERCISE_REMOVED")));

		// Ativa o treino -> imutabilidade: editar, remover ou reordenar prescrições em treino ACTIVE retorna 409.
		transition(coach, "/api/v1/training/trainings", trainingId, "ACTIVE");
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/{pid}", trainingId, firstPrescriptionId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "Agachamento Livre", "sets": 4, "repetitions": 10, "load": 100.0,
						  "intensityType": "RPE", "intensityValue": 8.0, "restSeconds": 90 }
						"""))
			.andExpect(status().isConflict());
		mockMvc.perform(delete("/api/v1/training/trainings/{id}/exercises/{pid}", trainingId, firstPrescriptionId)
				.header("Authorization", bearer(coach)))
			.andExpect(status().isConflict());
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/reorder", trainingId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"orderedPrescriptionIds\": [\"%s\"] }".formatted(firstPrescriptionId)))
			.andExpect(status().isConflict());

		// Finaliza treino -> segue imutável (409 Conflict).
		transition(coach, "/api/v1/training/trainings", trainingId, "FINISHED");
		mockMvc.perform(put("/api/v1/training/trainings/{id}/exercises/{pid}", trainingId, firstPrescriptionId)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "exerciseName": "Agachamento Livre", "sets": 4, "repetitions": 10, "load": 100.0,
						  "intensityType": "RPE", "intensityValue": 8.0, "restSeconds": 90 }
						"""))
			.andExpect(status().isConflict());
	}
}
