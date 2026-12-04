package com.fitness.procoach;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.security.application.AuthService;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.context.support.WebApplicationContextUtils;

/**
 * Suporte de testes de integração (T-058): registra coaches e atletas com token
 * JWT real (via HTTP), para exercitar a resolução server-side do coachId a
 * partir do subject do JWT — nunca {@code @WithMockUser}.
 */
public final class CoachAthleteTestSupport {

	private CoachAthleteTestSupport() {
	}

	public static String uniqueEmail(String prefix) {
		return prefix + "-" + UUID.randomUUID() + "@test.com";
	}

	public static String bearer(String token) {
		return "Bearer " + token;
	}

	/**
	 * Cria um coach autenticado e devolve o access token. O cadastro público foi
	 * removido na T-102 (convite-only), então o suporte usa a fachada da aplicação
	 * diretamente — o token continua sendo JWT real emitido pelo AuthService e o
	 * agregado Coach é criado como no fluxo de negócio (T-058).
	 */
	public static String registerCoach(MockMvc mockMvc, String email) throws Exception {
		AuthService authService = WebApplicationContextUtils
				.getRequiredWebApplicationContext(mockMvc.getDispatcherServlet().getServletContext())
				.getBean(AuthService.class);
		return authService.registerCoach("Coach Teste", email, "senha123!").tokens().accessToken();
	}

	/**
	 * Registra um atleta para o coach autenticado (token real) e devolve o id do
	 * atleta criado. O coachId é resolvido server-side a partir do JWT.
	 */
	public static String registerAthlete(MockMvc mockMvc, String coachToken) throws Exception {
		MvcResult result = mockMvc
				.perform(post("/api/v1/athletes")
						.header("Authorization", bearer(coachToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Ana Souza",
								  "sex": "FEMALE",
								  "birthDate": "1995-07-20",
								  "height": 165.50,
								  "weight": 60.20,
								  "goal": "HYPERTROPHY"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isString())
				.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}
}
