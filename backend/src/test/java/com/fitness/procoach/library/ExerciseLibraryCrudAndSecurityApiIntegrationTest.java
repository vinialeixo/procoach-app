package com.fitness.procoach.library;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerAthlete;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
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
 * T-041 (Issue #75) — Cobertura completa de CRUD, validações, soft-delete,
 * busca/filtros e isolamento de permissões (RBAC e multi-tenant) na API REST
 * da Biblioteca de Exercícios.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class ExerciseLibraryCrudAndSecurityApiIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	private String id(MvcResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private String athleteToken(String athleteId) {
		return authService
			.registerAthleteCredential(uniqueEmail("t041-lib-athlete"), "senha-Forte-123", UUID.fromString(athleteId))
			.tokens()
			.accessToken();
	}

	private String exercisePayload(String name, String muscleGroupsJson, String equipment, String execution) {
		return """
				{ "name": "%s", "muscleGroups": %s, "equipment": %s,
				  "execution": "%s", "commonErrors": ["Erro técnico"],
				  "progressions": ["Aumentar carga"], "regressions": ["Reduzir amplitude"],
				  "contraindications": [], "references": [] }
				""".formatted(name, muscleGroupsJson, equipment == null ? "null" : "\"" + equipment + "\"", execution);
	}

	private String createExercise(String coach, String name, String muscleGroupsJson) throws Exception {
		return id(mockMvc.perform(post("/api/v1/library/exercises")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content(exercisePayload(name, muscleGroupsJson, "BARRA_LIVRE", "Execute com controle.")))
			.andExpect(status().isCreated())
			.andReturn());
	}

	// ---- Isolamento de permissões (RBAC e multi-tenant) ----

	@Test
	void requisicaoSemAutenticacaoRecebe401NaBiblioteca() throws Exception {
		mockMvc.perform(get("/api/v1/library/exercises")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/library/exercises")
				.contentType(MediaType.APPLICATION_JSON)
				.content(exercisePayload("Supino", "[\"PEITO\"]", "BARRA_LIVRE", "Execução.")))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void atletaRecebe403EmTodasAsOperacoesDaBiblioteca() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-lib-rbac-coach"));
		String athleteId = registerAthlete(mockMvc, coach);
		String athlete = athleteToken(athleteId);
		String exerciseId = createExercise(coach, "Supino RBAC T041", "[\"PEITO\"]");
		String body = exercisePayload("Tentativa Atleta", "[\"PEITO\"]", "HALTERES", "Execução.");

		mockMvc.perform(get("/api/v1/library/exercises").header("Authorization", bearer(athlete)))
			.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/library/exercises/{id}", exerciseId).header("Authorization", bearer(athlete)))
			.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/v1/library/exercises")
				.header("Authorization", bearer(athlete))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
			.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/v1/library/exercises/{id}", exerciseId)
				.header("Authorization", bearer(athlete))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
			.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/v1/library/exercises/{id}", exerciseId).header("Authorization", bearer(athlete)))
			.andExpect(status().isForbidden());
	}

	@Test
	void outroCoachNaoEditaNemRemoveExercicioDeOutroCoachViaApi() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("t041-lib-owner"));
		String coachB = registerCoach(mockMvc, uniqueEmail("t041-lib-intruder"));
		String exerciseId = createExercise(coachA, "Remada Curvada Privada T041", "[\"COSTAS\"]");

		// Coach B tenta editar: 404 sem vazar existência.
		mockMvc.perform(put("/api/v1/library/exercises/{id}", exerciseId)
				.header("Authorization", bearer(coachB))
				.contentType(MediaType.APPLICATION_JSON)
				.content(exercisePayload("Hackeado", "[\"COSTAS\"]", "HALTERES", "Execução.")))
			.andExpect(status().isNotFound());

		// Coach B tenta remover: 404 sem vazar existência.
		mockMvc.perform(delete("/api/v1/library/exercises/{id}", exerciseId).header("Authorization", bearer(coachB)))
			.andExpect(status().isNotFound());

		// Exercício do Coach A permanece intacto na v1.
		mockMvc.perform(get("/api/v1/library/exercises/{id}", exerciseId).header("Authorization", bearer(coachA)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Remada Curvada Privada T041"))
			.andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.superseded").value(false));
	}

	// ---- Busca e filtros (nome, grupo muscular, combinado, isolamento) ----

	@Test
	void buscaComFiltrosIsoladosECombinadosRespeitandoIsolamentoDoCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("t041-lib-filter-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("t041-lib-filter-b"));
		String tag = "FilterTag" + UUID.randomUUID().toString().substring(0, 6);

		String chestId = createExercise(coachA, "Crucifixo " + tag, "[\"PEITO\"]");
		String legId = createExercise(coachA, "Leg Press " + tag, "[\"QUADRICEPS\", \"GLUTEOS\"]");
		String otherCoachId = createExercise(coachB, "Crucifixo " + tag, "[\"PEITO\"]");

		// Filtro somente por nome (case-insensitive): retorna ambos do Coach A, nunca do Coach B.
		mockMvc.perform(get("/api/v1/library/exercises")
				.header("Authorization", bearer(coachA))
				.param("name", tag.toLowerCase()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[*].id").value(hasItem(chestId)))
			.andExpect(jsonPath("$[*].id").value(hasItem(legId)))
			.andExpect(jsonPath("$[*].id").value(not(hasItem(otherCoachId))));

		// Filtro somente por grupo muscular: contém o exercício de quadríceps e não o de peito.
		mockMvc.perform(get("/api/v1/library/exercises")
				.header("Authorization", bearer(coachA))
				.param("muscleGroup", "QUADRICEPS"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].id").value(hasItem(legId)))
			.andExpect(jsonPath("$[*].id").value(not(hasItem(chestId))));

		// Filtro combinado nome + grupo muscular: retorna exatamente 1 resultado.
		mockMvc.perform(get("/api/v1/library/exercises")
				.header("Authorization", bearer(coachA))
				.param("name", tag)
				.param("muscleGroup", "PEITO"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(chestId));

		// Filtro combinado sem correspondência retorna lista vazia.
		mockMvc.perform(get("/api/v1/library/exercises")
				.header("Authorization", bearer(coachA))
				.param("name", tag)
				.param("muscleGroup", "PANTURRILHA"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));

		// Listagem sem filtros retorna apenas versões correntes (superseded=false).
		mockMvc.perform(get("/api/v1/library/exercises").header("Authorization", bearer(coachA)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].superseded").value(everyItem(org.hamcrest.Matchers.is(false))));
	}

	// ---- Soft-delete, versão substituída e erros de estado/recurso ----

	@Test
	void removerVersaoSubstituidaRetorna409ERemoverOuEditarJaExcluidoRetorna404() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-lib-lifecycle"));
		String v1Id = createExercise(coach, "Agachamento Frontal T041", "[\"QUADRICEPS\"]");

		// Cria v2 -> v1 fica substituída (congelada).
		MvcResult v2Res = mockMvc.perform(put("/api/v1/library/exercises/{id}", v1Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content(exercisePayload("Agachamento Frontal v2", "[\"QUADRICEPS\"]", "BARRA_LIVRE", "Nova execução.")))
			.andExpect(status().isOk())
			.andReturn();
		String v2Id = id(v2Res);

		// Remover a v1 (já substituída) é bloqueado com 409 Conflict.
		mockMvc.perform(delete("/api/v1/library/exercises/{id}", v1Id).header("Authorization", bearer(coach)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").isNotEmpty());

		// Remove a v2 (soft-delete): 204.
		mockMvc.perform(delete("/api/v1/library/exercises/{id}", v2Id).header("Authorization", bearer(coach)))
			.andExpect(status().isNoContent());

		// Editar ou remover novamente a v2 já excluída: 404.
		mockMvc.perform(put("/api/v1/library/exercises/{id}", v2Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content(exercisePayload("Tentativa", "[\"QUADRICEPS\"]", "BARRA_LIVRE", "Execução.")))
			.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/v1/library/exercises/{id}", v2Id).header("Authorization", bearer(coach)))
			.andExpect(status().isNotFound());

		// Recurso inexistente em GET/PUT/DELETE: 404.
		UUID unknown = UUID.randomUUID();
		mockMvc.perform(get("/api/v1/library/exercises/{id}", unknown).header("Authorization", bearer(coach)))
			.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/v1/library/exercises/{id}", unknown).header("Authorization", bearer(coach)))
			.andExpect(status().isNotFound());
	}

	// ---- Validações de entrada no POST e PUT ----

	@Test
	void criarEAtualizarRejeitamCamposObrigatoriosInvalidosCom400() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-lib-validation"));
		String exerciseId = createExercise(coach, "Desenvolvimento T041", "[\"OMBROS\"]");

		String[] invalidPayloads = {
				exercisePayload("   ", "[\"OMBROS\"]", "BARRA_LIVRE", "Execução válida."),
				exercisePayload("Nome válido", "[]", "BARRA_LIVRE", "Execução válida."),
				exercisePayload("Nome válido", "[\"OMBROS\"]", null, "Execução válida."),
				exercisePayload("Nome válido", "[\"OMBROS\"]", "BARRA_LIVRE", "   ")
		};

		for (String payload : invalidPayloads) {
			mockMvc.perform(post("/api/v1/library/exercises")
					.header("Authorization", bearer(coach))
					.contentType(MediaType.APPLICATION_JSON)
					.content(payload))
				.andExpect(status().isBadRequest());

			mockMvc.perform(put("/api/v1/library/exercises/{id}", exerciseId)
					.header("Authorization", bearer(coach))
					.contentType(MediaType.APPLICATION_JSON)
					.content(payload))
				.andExpect(status().isBadRequest());
		}
	}
}
