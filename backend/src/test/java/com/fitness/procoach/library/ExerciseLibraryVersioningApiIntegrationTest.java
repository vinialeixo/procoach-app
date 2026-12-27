package com.fitness.procoach.library;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.hamcrest.Matchers.nullValue;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * T-041 (QA) — Versionamento e ciclo de vida da Biblioteca de Exercícios no
 * nível da API REST (JWT real):
 *
 * <ul>
 * <li>US-036: exercício com campos científicos completos, incluindo referências
 * bibliográficas; busca por nome mostra somente a versão corrente.</li>
 * <li>Versionamento (regra inegociável): editar cria nova versão encadeada
 * (v1→v2) — a anterior fica congelada e não pode ser editada novamente (409);
 * nunca há sobrescrita.</li>
 * <li>Soft-delete (regra inegociável): remover some das consultas (GET 404,
 * busca vazia) sem apagar o registro fisicamente.</li>
 * <li>Visibilidade por autoria: só o coach criador vê/gerencia o exercício
 * (para outros coaches, 404 — sem vazar existência).</li>
 * </ul>
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class ExerciseLibraryVersioningApiIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	// ---- helpers ----

	private String id(MvcResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private String createExercise(String coach, String name) throws Exception {
		return id(mockMvc.perform(post("/api/v1/library/exercises")
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "name": "%s", "muscleGroups": ["PEITO", "TRICEPS"], "equipment": "BARRA_LIVRE",
						  "execution": "Desça a barra até o peito e empurre.", "commonErrors": ["Arquear a lombar"],
						  "progressions": ["Aumentar carga"], "regressions": ["Reduzir carga"],
						  "contraindications": ["Lesão no ombro em fase aguda"],
						  "references": [{ "authors": "Schoenfeld", "title": "Science and Development of Muscle Hypertrophy",
						    "source": "Human Kinetics", "year": 2021 }] }
						""".formatted(name)))
			.andExpect(status().isCreated())
			.andReturn());
	}

	// ---- US-036 + versionamento: editar cria nova versão; a anterior congela ----

	@Test
	void editarCriaNovaVersaoEAVersaoAntigaFicaCongelada() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-library"));
		String v1Id = createExercise(coach, "Supino reto com barra");

		MvcResult result = mockMvc
			.perform(put("/api/v1/library/exercises/{id}", v1Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "name": "Supino reto com pegada aberta", "muscleGroups": ["PEITO", "TRICEPS"],
						  "equipment": "BARRA_LIVRE", "execution": "Nova execução descrita.",
						  "commonErrors": ["Arquear a lombar"], "progressions": ["Aumentar carga"],
						  "regressions": ["Reduzir carga"], "contraindications": [],
						  "references": [{ "authors": "Schoenfeld", "title": "Hypertrophy",
						    "source": "Human Kinetics", "year": 2020 }] }
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.previousVersionId").value(v1Id))
			.andExpect(jsonPath("$.name").value("Supino reto com pegada aberta"))
			.andExpect(jsonPath("$.superseded").value(false))
			.andReturn();
		String v2Id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
		org.junit.jupiter.api.Assertions.assertNotEquals(v1Id, v2Id);

		// A v1 permanece legível pelo id, com o conteúdo original e congelada.
		mockMvc.perform(get("/api/v1/library/exercises/{id}", v1Id).header("Authorization", bearer(coach)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.name").value("Supino reto com barra"))
			.andExpect(jsonPath("$.superseded").value(true))
			.andExpect(jsonPath("$.references[0].authors").value("Schoenfeld"))
			.andExpect(jsonPath("$.references[0].year").value(2021));

		// A busca mostra somente a versão corrente (a antiga sai da listagem).
		mockMvc.perform(get("/api/v1/library/exercises")
				.header("Authorization", bearer(coach))
				.param("name", "pegada aberta"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(v2Id))
			.andExpect(jsonPath("$[0].version").value(2));
	}

	// ---- versionamento: a versão substituída não pode ser editada novamente ----

	@Test
	void versaoSubstituidaNaoPodeSerEditadaNovamente() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-library-409"));
		String v1Id = createExercise(coach, "Supino reto com barra");

		mockMvc.perform(put("/api/v1/library/exercises/{id}", v1Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "name": "Supino inclinado", "muscleGroups": ["PEITO"], "equipment": "HALTERES",
						  "execution": "Empurre os halteres.", "commonErrors": [], "progressions": [],
						  "regressions": [], "contraindications": [], "references": [] }
						"""))
			.andExpect(status().isOk());

		// Editar a versão antiga de novo: 409 — edite sempre a versão corrente.
		mockMvc.perform(put("/api/v1/library/exercises/{id}", v1Id)
				.header("Authorization", bearer(coach))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "name": "Outra edição", "muscleGroups": ["PEITO"], "equipment": "BARRA_LIVRE",
						  "execution": "Execução qualquer.", "commonErrors": [], "progressions": [],
						  "regressions": [], "contraindications": [], "references": [] }
						"""))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").isNotEmpty());
	}

	// ---- soft-delete: some das consultas, nunca delete físico ----

	@Test
	void remocaoFazSoftDeleteESomeDasConsultas() throws Exception {
		String coach = registerCoach(mockMvc, uniqueEmail("t041-library-del"));
		String exerciseId = createExercise(coach, "Agachamento exclusivo T041");

		mockMvc.perform(delete("/api/v1/library/exercises/{id}", exerciseId).header("Authorization", bearer(coach)))
			.andExpect(status().isNoContent());

		// Consulta por id: não encontrado (excluído logicamente).
		mockMvc.perform(get("/api/v1/library/exercises/{id}", exerciseId).header("Authorization", bearer(coach)))
			.andExpect(status().isNotFound());

		// Busca por nome: não aparece mais.
		mockMvc.perform(get("/api/v1/library/exercises")
				.header("Authorization", bearer(coach))
				.param("name", "exclusivo T041"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
	}

	// ---- visibilidade por autoria: só o coach criador vê o exercício ----

	@Test
	void exercicioSoEhVisivelParaOCoachAutor() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("t041-library-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("t041-library-b"));
		String exerciseId = createExercise(coachA, "Levantamento terra exclusivo T041");

		// O coach B não vê o exercício do coach A: 404 sem vazar existência...
		mockMvc.perform(get("/api/v1/library/exercises/{id}", exerciseId).header("Authorization", bearer(coachB)))
			.andExpect(status().isNotFound());

		// ...nem na busca...
		mockMvc.perform(get("/api/v1/library/exercises")
				.header("Authorization", bearer(coachB))
				.param("name", "exclusivo T041"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));

		// ...enquanto o autor enxerga normalmente, com createdBy = ele mesmo.
		mockMvc.perform(get("/api/v1/library/exercises/{id}", exerciseId).header("Authorization", bearer(coachA)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Levantamento terra exclusivo T041"))
			.andExpect(jsonPath("$.superseded").value(false))
			.andExpect(jsonPath("$.previousVersionId").value(nullValue()));
	}

}
