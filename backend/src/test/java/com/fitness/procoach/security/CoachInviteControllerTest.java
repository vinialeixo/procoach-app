package com.fitness.procoach.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.audit.domain.AuditLog;
import com.fitness.procoach.coach.domain.Coach;
import com.fitness.procoach.coach.domain.CoachId;
import com.fitness.procoach.coach.domain.CoachRepository;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.application.CoachInviteService;
import com.fitness.procoach.security.domain.CoachInviteRepository;
import com.fitness.procoach.security.domain.Permission;
import com.fitness.procoach.security.domain.Role;
import com.fitness.procoach.security.domain.RoleRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;
import com.fitness.procoach.security.infrastructure.CoachInviteJpaRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * T-103/US-043: convite de coach (token de uso único), preview/aceite públicos,
 * vínculo da credencial, auditoria e concorrência.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CoachInviteControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private CoachInviteService inviteService;

	@Autowired
	private CoachInviteRepository inviteRepository;

	@Autowired
	private CoachInviteJpaRepository inviteJpaRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RoleRepository roleRepository;

	@Autowired
	private CoachRepository coachRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private AuditService auditService;

	private record PendingCoach(UUID coachId, UUID userId, String email, String name) {
	}

	private PendingCoach createPendingCoach(String name) {
		String email = "coach-invite-" + UUID.randomUUID() + "@test.com";
		Role role = roleRepository.findByName(AuthService.COACH_ROLE)
				.orElseGet(() -> roleRepository.save(Role.create(AuthService.COACH_ROLE,
						Set.of(Permission.MANAGE_ATHLETES))));
		User user = User.create(email, email,
				passwordEncoder.encode("temporaria-" + UUID.randomUUID()), Set.of(role.getId()));
		user.disable();
		User saved = userRepository.save(user);
		Coach coach = Coach.register(CoachId.generate(), saved.getId(), name);
		coachRepository.save(coach);
		return new PendingCoach(coach.id().value(), saved.getId(), email, name);
	}

	private CoachInviteService.CreatedInvite issue(PendingCoach coach) {
		return inviteService.issue(UUID.randomUUID(), coach.coachId(), coach.userId(), coach.email());
	}

	private void accept(String token, String password, int expectedStatus) throws Exception {
		mockMvc.perform(post("/api/v1/auth/coach-invites/{token}/accept", token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"password\": \"%s\" }".formatted(password)))
				.andExpect(status().is(expectedStatus));
	}

	private List<String> auditEvents(UUID aggregateId) {
		return auditService.findByAggregate(aggregateId).stream().map(AuditLog::getEventType).toList();
	}

	@Test
	void aceiteGravaSenhaHabilitaCoachEDevolveSessao() throws Exception {
		PendingCoach coach = createPendingCoach("Marina Costa");
		CoachInviteService.CreatedInvite created = issue(coach);

		assertThat(created.emailSent()).isFalse();
		assertThat(created.token()).isNotBlank();
		assertThat(inviteJpaRepository.findByCoachId(coach.coachId())).hasSize(1);
		var row = inviteJpaRepository.findByCoachId(coach.coachId()).get(0);
		// Banco guarda só o hash SHA-256 do token, nunca o token em si.
		assertThat(row.getTokenHash()).isNotEqualTo(created.token()).hasSize(64);

		mockMvc.perform(get("/api/v1/auth/coach-invites/{token}", created.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.coachName").value("Marina Costa"))
				.andExpect(jsonPath("$.email").value(coach.email()));

		mockMvc.perform(post("/api/v1/auth/coach-invites/{token}/accept", created.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"password\": \"senha-Forte-123\" }"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("COACH"))
				.andExpect(jsonPath("$.athleteId").doesNotExist())
				.andExpect(jsonPath("$.mustChangePassword").value(false))
				.andExpect(jsonPath("$.accessToken").isNotEmpty());

		User after = userRepository.findById(coach.userId()).orElseThrow();
		assertThat(after.isEnabled()).isTrue();
		assertThat(passwordEncoder.matches("senha-Forte-123", after.getPasswordHash())).isTrue();
		assertThat(auditEvents(created.inviteId())).contains("COACH_INVITED", "COACH_INVITE_ACCEPTED");

		// O coach consegue logar com a senha definida no aceite.
		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"email\": \"%s\", \"password\": \"senha-Forte-123\" }".formatted(coach.email())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("COACH"));
	}

	@Test
	void conviteSoPodeSerAceitoUmaVez() throws Exception {
		PendingCoach coach = createPendingCoach("Coach Único");
		String token = issue(coach).token();

		accept(token, "senha-Forte-123", 200);
		accept(token, "outra-senha-456", 404);
		mockMvc.perform(get("/api/v1/auth/coach-invites/{token}", token)).andExpect(status().isNotFound());
	}

	@Test
	void tokenInexistenteExpiradoOuRevogadoRetorna404() throws Exception {
		mockMvc.perform(get("/api/v1/auth/coach-invites/{token}", "nao-existe")).andExpect(status().isNotFound());
		accept("nao-existe", "senha-Forte-123", 404);

		PendingCoach expiredCoach = createPendingCoach("Coach Expirado");
		CoachInviteService.CreatedInvite expired = issue(expiredCoach);
		var row = inviteJpaRepository.findByCoachId(expiredCoach.coachId()).get(0);
		row.setExpiresAt(Instant.now().minusSeconds(60));
		inviteJpaRepository.save(row);
		mockMvc.perform(get("/api/v1/auth/coach-invites/{token}", expired.token()))
				.andExpect(status().isNotFound());

		PendingCoach revokedCoach = createPendingCoach("Coach Revogado");
		CoachInviteService.CreatedInvite revoked = issue(revokedCoach);
		inviteService.revoke(UUID.randomUUID(), revokedCoach.coachId());
		mockMvc.perform(get("/api/v1/auth/coach-invites/{token}", revoked.token()))
				.andExpect(status().isNotFound());
		assertThat(auditEvents(revoked.inviteId())).contains("COACH_INVITE_REVOKED");
	}

	@Test
	void reenvioRevogaConviteAnteriorEEmiteNovo() throws Exception {
		PendingCoach coach = createPendingCoach("Coach Reenvio");
		CoachInviteService.CreatedInvite first = issue(coach);

		CoachInviteService.CreatedInvite second = inviteService.resend(UUID.randomUUID(), coach.coachId());

		assertThat(second.token()).isNotEqualTo(first.token());
		mockMvc.perform(get("/api/v1/auth/coach-invites/{token}", first.token())).andExpect(status().isNotFound());
		mockMvc.perform(get("/api/v1/auth/coach-invites/{token}", second.token())).andExpect(status().isOk());
		assertThat(auditEvents(second.inviteId())).contains("COACH_INVITE_RESENT");
		assertThat(inviteRepository.findOpenByCoachId(coach.coachId())).hasSize(1);
	}

	@Test
	void senhaCurtaNaoConsomeOConvite() throws Exception {
		PendingCoach coach = createPendingCoach("Coach Senha");
		String token = issue(coach).token();

		accept(token, "curta", 400);
		accept(token, "senha-Forte-123", 200);
	}

	@Test
	void doisAceitesSimultaneosNaoCriamDuasCredenciais() throws Exception {
		PendingCoach coach = createPendingCoach("Coach Corrida");
		String token = issue(coach).token();
		// (coach usado nas asserções finais: uma única credencial e nenhum convite aberto.)

		int clients = 2;
		ExecutorService executor = Executors.newFixedThreadPool(clients);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Integer>> statuses = new ArrayList<>();
		try {
			for (int i = 0; i < clients; i++) {
				statuses.add(executor.submit(() -> {
					start.await();
					return mockMvc.perform(post("/api/v1/auth/coach-invites/{token}/accept", token)
									.contentType(MediaType.APPLICATION_JSON)
									.content("{ \"password\": \"senha-Forte-123\" }"))
							.andReturn().getResponse().getStatus();
				}));
			}
			start.countDown();
			List<Integer> results = new ArrayList<>();
			for (Future<Integer> future : statuses) {
				results.add(future.get(30, TimeUnit.SECONDS));
			}
			assertThat(results).containsOnly(HttpStatus.OK.value(), HttpStatus.NOT_FOUND.value());
			assertThat(results).containsExactlyInAnyOrder(HttpStatus.OK.value(), HttpStatus.NOT_FOUND.value());
		}
		finally {
			executor.shutdownNow();
		}

		assertThat(userRepository.findByEmail(coach.email())).isPresent();
		assertThat(inviteRepository.findOpenByCoachId(coach.coachId())).isEmpty();
	}
}
