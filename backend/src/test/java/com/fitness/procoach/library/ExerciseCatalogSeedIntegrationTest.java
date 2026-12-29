package com.fitness.procoach.library;

import static com.fitness.procoach.CoachAthleteTestSupport.bearer;
import static com.fitness.procoach.CoachAthleteTestSupport.registerCoach;
import static com.fitness.procoach.CoachAthleteTestSupport.uniqueEmail;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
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

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.library.application.ExerciseApplicationService;
import com.fitness.procoach.library.domain.BaseExerciseCatalog;
import com.fitness.procoach.library.domain.Equipment;
import com.fitness.procoach.library.domain.Exercise;
import com.fitness.procoach.library.domain.MuscleGroup;
import com.jayway.jsonpath.JsonPath;

/**
 * Testes de integração do seed idempotente da biblioteca base de exercícios (Issue #194).
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class ExerciseCatalogSeedIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ExerciseApplicationService exerciseService;

	@Test
	void novoCoachRecebeCatalogoBaseAutomaticamenteECobrePrincipaisGrupos() throws Exception {
		String coachToken = registerCoach(mockMvc, uniqueEmail("seed-coach"));
		int expectedSize = BaseExerciseCatalog.exercises().size();
		assertTrue(expectedSize >= 40 && expectedSize <= 60,
				"Catálogo base deve ter entre 40 e 60 exercícios, mas tem " + expectedSize);

		MvcResult result = mockMvc.perform(get("/api/v1/library/exercises")
					.header("Authorization", bearer(coachToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(expectedSize)))
				.andReturn();

		String json = result.getResponse().getContentAsString();
		List<String> names = JsonPath.read(json, "$[*].name");
		List<String> executions = JsonPath.read(json, "$[*].execution");
		List<String> equipments = JsonPath.read(json, "$[*].equipment");
		List<List<String>> muscleGroupLists = JsonPath.read(json, "$[*].muscleGroups");

		assertTrue(names.stream().noneMatch(String::isBlank));
		assertTrue(executions.stream().noneMatch(String::isBlank));
		assertTrue(equipments.stream().distinct().count() >= 5, "Deve cobrir equipamentos variados");

		Set<MuscleGroup> coveredGroups = EnumSet.noneOf(MuscleGroup.class);
		for (List<String> groups : muscleGroupLists) {
			assertFalse(groups.isEmpty());
			for (String g : groups) {
				coveredGroups.add(MuscleGroup.valueOf(g));
			}
		}
		for (MuscleGroup required : List.of(
				MuscleGroup.PEITO, MuscleGroup.COSTAS, MuscleGroup.OMBROS,
				MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.QUADRICEPS,
				MuscleGroup.POSTERIOR_DE_COXA, MuscleGroup.GLUTEOS,
				MuscleGroup.PANTURRILHA, MuscleGroup.ABDOMEN)) {
			assertTrue(coveredGroups.contains(required), "Grupo muscular obrigatório ausente: " + required);
		}
	}

	@Test
	void seedEIdempotenteENaoDuplicaExercicios() {
		UUID coachUserId = UUID.randomUUID();

		int first = exerciseService.seedBaseCatalogForCoach(coachUserId);
		int second = exerciseService.seedBaseCatalogForCoach(coachUserId);

		assertEquals(BaseExerciseCatalog.exercises().size(), first);
		assertEquals(0, second);
		List<Exercise> all = exerciseService.searchByCoach(coachUserId, null, null);
		assertEquals(first, all.size());
		assertTrue(all.stream().allMatch(e -> coachUserId.equals(e.getCreatedBy())));
	}

	@Test
	void coachQueJaPossuiExercicioNaoRecebeSeedNemPerdeExerciciosExistentes() {
		UUID existingCoachId = UUID.randomUUID();
		Exercise custom = exerciseService.create(new ExerciseApplicationService.CreateExerciseCommand(
				"Exercício Customizado Exclusivo",
				List.of(MuscleGroup.PEITO),
				Equipment.HALTERES,
				"Execução customizada.",
				List.of(), List.of(), List.of(), List.of(), List.of(),
				existingCoachId));

		int seeded = exerciseService.seedBaseCatalogForCoach(existingCoachId);
		assertEquals(0, seeded);

		List<Exercise> exercises = exerciseService.searchByCoach(existingCoachId, null, null);
		assertEquals(1, exercises.size());
		assertEquals(custom.getId(), exercises.get(0).getId());
	}

	@Test
	void exercicioBasePodeSerBuscadoEditadoVersionadoEIsoladoPorCoach() throws Exception {
		String coachA = registerCoach(mockMvc, uniqueEmail("seed-edit-a"));
		String coachB = registerCoach(mockMvc, uniqueEmail("seed-edit-b"));

		MvcResult searchResult = mockMvc.perform(get("/api/v1/library/exercises")
					.header("Authorization", bearer(coachA))
					.param("name", "Supino Reto com Barra")
					.param("muscleGroup", "PEITO"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
				.andExpect(jsonPath("$[0].name").value("Supino Reto com Barra"))
				.andExpect(jsonPath("$[0].version").value(1))
				.andReturn();

		String seededId = JsonPath.read(searchResult.getResponse().getContentAsString(), "$[0].id");

		// Coach B não enxerga exercício do Coach A (visibilidade preservada)
		mockMvc.perform(get("/api/v1/library/exercises/{id}", seededId)
					.header("Authorization", bearer(coachB)))
				.andExpect(status().isNotFound());

		// Coach A edita o exercício base → cria versão 2
		MvcResult updated = mockMvc.perform(put("/api/v1/library/exercises/{id}", seededId)
					.header("Authorization", bearer(coachA))
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "name": "Supino Reto com Barra (Adaptado)",
							  "muscleGroups": ["PEITO", "TRICEPS"],
							  "equipment": "BARRA_LIVRE",
							  "execution": "Descer com pausa de 1s no peito e empurrar.",
							  "commonErrors": ["Tirar o quadril do banco"],
							  "progressions": ["Aumentar carga"],
							  "regressions": ["Usar halteres"],
							  "contraindications": [],
							  "references": []
							}
							"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Supino Reto com Barra (Adaptado)"))
				.andExpect(jsonPath("$.version").value(2))
				.andExpect(jsonPath("$.previousVersionId").value(seededId))
				.andReturn();

		String v2Id = JsonPath.read(updated.getResponse().getContentAsString(), "$.id");
		assertNotEquals(seededId, v2Id);
	}
}
