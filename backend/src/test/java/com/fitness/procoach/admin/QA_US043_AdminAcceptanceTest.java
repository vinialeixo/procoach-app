package com.fitness.procoach.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.athlete.application.AthleteApplicationService;
import com.fitness.procoach.athlete.application.AthleteApplicationService.ChangeStatusCommand;
import com.fitness.procoach.athlete.application.AthleteApplicationService.RemoveAthleteCommand;
import com.fitness.procoach.athlete.application.AthleteApplicationService.RegisterAthleteCommand;
import com.fitness.procoach.athlete.domain.Athlete;
import com.fitness.procoach.athlete.domain.AthleteStatus;
import com.fitness.procoach.athlete.domain.Goal;
import com.fitness.procoach.athlete.domain.Sex;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.audit.domain.AuditLog;
import com.fitness.procoach.coach.domain.CoachId;
import com.fitness.procoach.coach.domain.CoachRepository;
import com.fitness.procoach.coach.domain.CoachStatus;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.domain.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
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
 * QA independente — US-043 (Painel Admin, T-102 a T-106).
 *
 * Testes derivados estritamente dos critérios de aceite da US-043 e regras
 * inegociáveis (RBAC/isolamento, soft-delete, AuditLog apenas em escritas,
 * convite-only, bloqueio com atletas ativos e casos de borda).
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QA_US043_AdminAcceptanceTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	@Autowired
	private CoachRepository coachRepository;

	@Autowired
	private AthleteApplicationService athleteService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private AuditService auditService;

	private static String unique(String prefix) {
		return prefix + "-" + UUID.randomUUID();
	}

	private static String bearer(String token) {
		return "Bearer " + token;
	}

	private String adminToken() {
		return authService.login("admin", "procoach").tokens().accessToken();
	}

	private UUID adminUserId() {
		return userRepository.findByUsername("admin").orElseThrow().getId();
	}

	private record CreatedCoachInfo(UUID coachId, UUID userId, String email, String inviteToken) {
	}

	private CreatedCoachInfo createCoachViaAdminApi(String name, String email) throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "%s", "email": "%s"}
								""".formatted(name, email)))
				.andExpect(status().isCreated())
				.andReturn();
		String body = res.getResponse().getContentAsString();
		return new CreatedCoachInfo(
				UUID.fromString(JsonPath.read(body, "$.coachId")),
				UUID.fromString(JsonPath.read(body, "$.userId")),
				JsonPath.read(body, "$.email"),
				JsonPath.read(body, "$.invite.token"));
	}

	private CreatedCoachInfo createCoachViaAdminApi(String prefix) throws Exception {
		return createCoachViaAdminApi(unique("Coach QA"), unique(prefix) + "@test.com");
	}

	private Athlete registerAthlete(UUID coachUserId, String name) {
		return athleteService.register(new RegisterAthleteCommand(
				coachUserId, name, Sex.MALE, LocalDate.of(1994, 5, 10),
				new BigDecimal("178.0"), new BigDecimal("76.0"), Goal.HYPERTROPHY, null));
	}

	// =========================================================================
	// Critérios 1, 2 e 10 — RBAC, isolamento e remoção do cadastro público
	// =========================================================================

	@Test
	void endpointsAdminExigemAutenticacaoRetornando401SemToken() throws Exception {
		UUID someId = UUID.randomUUID();

		mockMvc.perform(get("/api/v1/admin/summary")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/admin/coaches")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/admin/coaches/{id}", someId)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/admin/coaches/{id}/athletes", someId)).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/admin/coaches")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Anon\",\"email\":\"anon@test.com\"}"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", someId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"SUSPENDED\",\"reason\":\"teste\"}"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/admin/admins")).andExpect(status().isUnauthorized());
		mockMvc.perform(put("/api/v1/admin/me/password")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"procoach\",\"newPassword\":\"NovaSenha123!\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void coachEAtletaSaoBloqueadosCom403EmTodasAsEscritasAdmin() throws Exception {
		CreatedCoachInfo target = createCoachViaAdminApi("qa-rbac-target");
		String coachToken = authService.registerCoach("Coach Intruso", unique("qa-coach-intruso") + "@test.com",
				"senha123!").tokens().accessToken();
		String athleteToken = authService.registerAthleteCredential(unique("qa-athlete-intruso") + "@test.com",
				"senha123!", UUID.randomUUID()).tokens().accessToken();

		for (String token : List.of(coachToken, athleteToken)) {
			mockMvc.perform(post("/api/v1/admin/coaches")
							.header("Authorization", bearer(token))
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"name\":\"X\",\"email\":\"x-" + UUID.randomUUID() + "@test.com\"}"))
					.andExpect(status().isForbidden());
			mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", target.coachId())
							.header("Authorization", bearer(token))
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"status\":\"SUSPENDED\",\"reason\":\"tentativa\"}"))
					.andExpect(status().isForbidden());
			mockMvc.perform(post("/api/v1/admin/coaches/{id}/invites/resend", target.coachId())
							.header("Authorization", bearer(token)))
					.andExpect(status().isForbidden());
			mockMvc.perform(delete("/api/v1/admin/coaches/{id}/invites", target.coachId())
							.header("Authorization", bearer(token)))
					.andExpect(status().isForbidden());
			mockMvc.perform(put("/api/v1/admin/me/password")
							.header("Authorization", bearer(token))
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"currentPassword\":\"senha123!\",\"newPassword\":\"NovaSenha123!\"}"))
					.andExpect(status().isForbidden());
			mockMvc.perform(put("/api/v1/admin/admins/{id}/password", adminUserId())
							.header("Authorization", bearer(token))
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"newPassword\":\"NovaSenha123!\"}"))
					.andExpect(status().isForbidden());
		}
	}

	@Test
	void adminNaoAcessaEndpointsClinicosOuDeCoachAtleta() throws Exception {
		String token = adminToken();
		String randomAthleteId = UUID.randomUUID().toString();

		mockMvc.perform(get("/api/v1/athletes").header("Authorization", bearer(token)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/assessments").param("athleteId", randomAthleteId)
						.header("Authorization", bearer(token)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/diets").param("athleteId", randomAthleteId)
						.header("Authorization", bearer(token)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/training/plans/athlete/{athleteId}", randomAthleteId)
						.header("Authorization", bearer(token)))
				.andExpect(status().isForbidden());
	}

	@Test
	void cadastroPublicoDeCoachNaoExisteParaUsuarioAnonimo() throws Exception {
		MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Publico", "email": "%s", "password": "Password123!"}
								""".formatted(unique("qa-pub") + "@test.com")))
				.andReturn();
		int statusCode = res.getResponse().getStatus();
		assertThat(statusCode).isIn(401, 404);
	}

	// =========================================================================
	// Critério 9 — Leituras administrativas NÃO geram AuditLog
	// =========================================================================

	@Test
	void leiturasAdministrativasNaoGeramAuditLog() throws Exception {
		CreatedCoachInfo coach = createCoachViaAdminApi("qa-audit-read");
		registerAthlete(coach.userId(), "Atleta Leitura");
		String token = adminToken();

		int auditCountBefore = auditService.findAll().size();

		mockMvc.perform(get("/api/v1/admin/summary").header("Authorization", bearer(token)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/admin/coaches").header("Authorization", bearer(token)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/admin/coaches/{id}", coach.coachId()).header("Authorization", bearer(token)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/admin/coaches/{id}/athletes", coach.coachId())
						.header("Authorization", bearer(token)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/admin/admins").header("Authorization", bearer(token)))
				.andExpect(status().isOk());

		assertThat(auditService.findAll().size()).isEqualTo(auditCountBefore);
	}

	// =========================================================================
	// Critérios 4 e 5 — Criação por convite, bordas e actor do JWT
	// =========================================================================

	@Test
	void criarCoachComEmailDuplicadoEmOutraCaixaRetorna409() throws Exception {
		String lowerEmail = unique("qa-dup-case") + "@test.com";
		createCoachViaAdminApi("Coach Original", lowerEmail);

		mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name": "Coach Caixa Alta", "email": "%s"}
								""".formatted(lowerEmail.toUpperCase(Locale.ROOT))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
	}

	@Test
	void criarCoachComCamposObrigatoriosAusentesOuInvalidosRetorna400() throws Exception {
		String token = adminToken();

		mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"\",\"email\":\"valido@test.com\"}"))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Nome Valido\",\"email\":\"email-invalido\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void camposForjadosNoBodySaoIgnoradosEAtorDoAuditLogEhSubDoJwt() throws Exception {
		UUID forgedCoachId = UUID.randomUUID();
		UUID forgedActorId = UUID.randomUUID();
		String email = unique("qa-forged") + "@test.com";

		MvcResult res = mockMvc.perform(post("/api/v1/admin/coaches")
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"coachId": "%s", "actorId": "%s", "name": "Coach Forjado", "email": "%s"}
								""".formatted(forgedCoachId, forgedActorId, email)))
				.andExpect(status().isCreated())
				.andReturn();

		UUID createdCoachId = UUID.fromString(JsonPath.read(res.getResponse().getContentAsString(), "$.coachId"));
		assertThat(createdCoachId).isNotEqualTo(forgedCoachId);

		List<AuditLog> events = auditService.findByAggregate(createdCoachId);
		assertThat(events).anyMatch(e -> e.getEventType().equals("COACH_CREATED")
				&& e.getActorId().equals(adminUserId())
				&& !e.getActorId().equals(forgedActorId));
	}

	@Test
	void reenvioERevogacaoAposAceiteDoConviteRetornam409() throws Exception {
		CreatedCoachInfo created = createCoachViaAdminApi("qa-pos-aceite");

		mockMvc.perform(post("/api/v1/auth/coach-invites/{token}/accept", created.inviteToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"password\":\"SenhaForte123!\"}"))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/invites/resend", created.coachId())
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVITE_NOT_PENDING"));

		mockMvc.perform(delete("/api/v1/admin/coaches/{id}/invites", created.coachId())
						.header("Authorization", bearer(adminToken())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVITE_NOT_PENDING"));
	}

	// =========================================================================
	// Critérios 4, 6 e 7 — Inconsistência de convite após suspensão/arquivamento
	// =========================================================================

	@Test
	void coachSuspensoNaoPodeAceitarConvitePendenteEObtterSessao() throws Exception {
		CreatedCoachInfo created = createCoachViaAdminApi("qa-susp-invite");

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"SUSPENDED\",\"reason\":\"suspenso antes do aceite\"}"))
				.andExpect(status().isOk());

		MvcResult acceptRes = mockMvc.perform(post("/api/v1/auth/coach-invites/{token}/accept", created.inviteToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"password\":\"SenhaForte123!\"}"))
				.andReturn();

		assertThat(acceptRes.getResponse().getStatus())
				.as("Coach SUSPENDED não pode aceitar convite pendente e receber sessão ativa")
				.isNotEqualTo(200);
	}

	@Test
	void coachArquivadoNaoPodeAceitarConvitePendenteEObtterSessao() throws Exception {
		CreatedCoachInfo created = createCoachViaAdminApi("qa-canc-invite");

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CANCELLED\",\"reason\":\"arquivado antes do aceite\"}"))
				.andExpect(status().isOk());

		MvcResult acceptRes = mockMvc.perform(post("/api/v1/auth/coach-invites/{token}/accept", created.inviteToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"password\":\"SenhaForte123!\"}"))
				.andReturn();

		assertThat(acceptRes.getResponse().getStatus())
				.as("Coach CANCELLED não pode aceitar convite pendente e receber sessão ativa")
				.isNotEqualTo(200);
	}

	@Test
	void naoPermiteReenviarConviteParaCoachArquivado() throws Exception {
		CreatedCoachInfo created = createCoachViaAdminApi("qa-resend-canc");

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CANCELLED\",\"reason\":\"arquivamento definitivo\"}"))
				.andExpect(status().isOk());

		MvcResult resendRes = mockMvc.perform(post("/api/v1/admin/coaches/{id}/invites/resend", created.coachId())
						.header("Authorization", bearer(adminToken())))
				.andReturn();

		assertThat(resendRes.getResponse().getStatus())
				.as("Não deve ser possível reenviar convite para coach CANCELLED")
				.isIn(404, 409);
	}

	// =========================================================================
	// Critérios 6 e 7 — Motivo obrigatório, soft-delete e bloqueio de sessão
	// =========================================================================

	@Test
	void suspenderEArquivarExigemMotivoObrigatorio() throws Exception {
		CreatedCoachInfo created = createCoachViaAdminApi("qa-motivo");
		String token = adminToken();

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"SUSPENDED\",\"reason\":\"   \"}"))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CANCELLED\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void arquivarCoachComApenasAtletasPausadosFinalizadosOuRemovidosEhPermitidoESoftDeletePreservaRegistro()
			throws Exception {
		CreatedCoachInfo created = createCoachViaAdminApi("qa-nonactive-athletes");
		Athlete paused = registerAthlete(created.userId(), "Atleta Pausado");
		Athlete finished = registerAthlete(created.userId(), "Atleta Finalizado");
		Athlete deleted = registerAthlete(created.userId(), "Atleta Removido");

		athleteService.changeStatus(new ChangeStatusCommand(created.userId(), paused.id().value(),
				AthleteStatus.PAUSED, "férias"));
		athleteService.changeStatus(new ChangeStatusCommand(created.userId(), finished.id().value(),
				AthleteStatus.FINISHED, "alta"));
		athleteService.remove(new RemoveAthleteCommand(created.userId(), deleted.id().value()));

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CANCELLED\",\"reason\":\"sem atletas ativos\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		// Soft-delete: registro preservado no banco com status CANCELLED.
		assertThat(coachRepository.findById(CoachId.of(created.coachId())))
				.isPresent()
				.get()
				.extracting(c -> c.status())
				.isEqualTo(CoachStatus.CANCELLED);
	}

	@Test
	void coachSuspensoEArquivadoViaHttpNaoLogamNemRenovamToken() throws Exception {
		// 1) Suspenso via HTTP
		CreatedCoachInfo toSuspend = createCoachViaAdminApi("qa-http-suspend");
		MvcResult acceptSuspend = mockMvc.perform(post("/api/v1/auth/coach-invites/{token}/accept",
						toSuspend.inviteToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"password\":\"SenhaForte123!\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String suspendRefresh = JsonPath.read(acceptSuspend.getResponse().getContentAsString(), "$.refreshToken");

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", toSuspend.coachId())
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"SUSPENDED\",\"reason\":\"bloqueio imediato\"}"))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "SenhaForte123!"}
								""".formatted(toSuspend.email())))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/v1/auth/refresh")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"refreshToken\":\"" + suspendRefresh + "\"}"))
				.andExpect(status().isUnauthorized());

		// 2) Arquivado via HTTP
		CreatedCoachInfo toCancel = createCoachViaAdminApi("qa-http-cancel");
		MvcResult acceptCancel = mockMvc.perform(post("/api/v1/auth/coach-invites/{token}/accept",
						toCancel.inviteToken())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"password\":\"SenhaForte123!\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String cancelRefresh = JsonPath.read(acceptCancel.getResponse().getContentAsString(), "$.refreshToken");

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", toCancel.coachId())
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"CANCELLED\",\"reason\":\"encerramento\"}"))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "SenhaForte123!"}
								""".formatted(toCancel.email())))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/v1/auth/refresh")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"refreshToken\":\"" + cancelRefresh + "\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void transicoesInvalidasDeStatusRetornam409() throws Exception {
		CreatedCoachInfo created = createCoachViaAdminApi("qa-transicoes");
		String token = adminToken();

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"ACTIVE\",\"reason\":\"já ativo\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_COACH_STATUS_TRANSITION"));

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"SUSPENDED\",\"reason\":\"primeira suspensão\"}"))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/admin/coaches/{id}/status", created.coachId())
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\":\"SUSPENDED\",\"reason\":\"segunda suspensão\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_COACH_STATUS_TRANSITION"));
	}

	// =========================================================================
	// Critério 8 — Gestão de admins (bordas de segurança)
	// =========================================================================

	@Test
	void resetDeSenhaDeUsuarioNaoAdminRetorna404ENaoAlteraCredencialDoCoach() throws Exception {
		String coachEmail = unique("qa-coach-noreset") + "@test.com";
		AuthService.CoachRegistration coach = authService.registerCoach("Coach Alvo", coachEmail, "SenhaOriginal123!");

		mockMvc.perform(put("/api/v1/admin/admins/{userId}/password", coach.userId())
						.header("Authorization", bearer(adminToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"newPassword\":\"TentativaReset123!\"}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("ADMIN_NOT_FOUND"));

		// Coach continua logando normalmente com a senha original.
		assertThat(authService.login(coachEmail, "SenhaOriginal123!").tokens().role()).isEqualTo("COACH");
	}

	@Test
	void criarAdminComUsernameDuplicadoEmOutraCaixaRetorna409() throws Exception {
		String username = unique("qa-admin-case");
		String token = adminToken();

		mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"username": "%s", "email": "%s", "password": "SenhaInicial123!"}
								""".formatted(username, username + "@test.com")))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"username": "%s", "email": "%s", "password": "SenhaInicial123!"}
								""".formatted(username.toUpperCase(Locale.ROOT), unique("qa-admin-other") + "@test.com")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("USERNAME_IN_USE"));
	}

	@Test
	void resetDeSenhaDeOutroAdminRejeitaSenhaPadraoProcoach() throws Exception {
		String username = unique("qa-admin-reset-default");
		String token = adminToken();
		MvcResult created = mockMvc.perform(post("/api/v1/admin/admins")
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"username": "%s", "email": "%s", "password": "SenhaInicial123!"}
								""".formatted(username, username + "@test.com")))
				.andExpect(status().isCreated())
				.andReturn();
		UUID targetId = UUID.fromString(JsonPath.read(created.getResponse().getContentAsString(), "$.id"));

		mockMvc.perform(put("/api/v1/admin/admins/{userId}/password", targetId)
						.header("Authorization", bearer(token))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"newPassword\":\"procoach\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));
	}
}
