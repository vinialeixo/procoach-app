package com.fitness.procoach.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.audit.domain.AuditLog;
import com.fitness.procoach.security.application.AuthRateLimiter;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.application.LoginAttemptTracker;
import com.fitness.procoach.security.application.PasswordResetMailer;
import com.fitness.procoach.security.application.PasswordResetService;
import com.fitness.procoach.security.domain.PasswordResetToken;
import com.fitness.procoach.security.domain.PasswordResetTokenRepository;

/**
 * Testes de integração do fluxo de recuperação e troca de senha (issue #146):
 * forgot-password, reset-password, change-password, expiração/reuso de token,
 * revogação de refresh tokens e auditoria.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, PasswordResetIntegrationTest.MailerTestConfig.class })
class PasswordResetIntegrationTest {

	@TestConfiguration
	static class MailerTestConfig {
		@Bean
		@Primary
		RecordingMailer recordingPasswordResetMailer() {
			return new RecordingMailer();
		}
	}

	static class RecordingMailer implements PasswordResetMailer {
		final List<ResetEmail> sent = new CopyOnWriteArrayList<>();

		@Override
		public boolean available() {
			return true;
		}

		@Override
		public boolean send(ResetEmail email) {
			sent.add(email);
			return true;
		}

		void clear() {
			sent.clear();
		}
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	@Autowired
	private PasswordResetTokenRepository resetTokenRepository;

	@Autowired
	private AuditService auditService;

	@Autowired
	private AuthRateLimiter rateLimiter;

	@Autowired
	private LoginAttemptTracker loginAttemptTracker;

	@Autowired
	private RecordingMailer passwordResetMailer;

	@BeforeEach
	void setUp() {
		rateLimiter.reset();
		loginAttemptTracker.reset();
		passwordResetMailer.clear();
	}

	private static String uniqueEmail(String prefix) {
		return prefix + "-" + UUID.randomUUID() + "@test.com";
	}

	@Test
	void forgotPasswordReturnsGeneric202ForUnknownEmailWithoutSendingMail() throws Exception {
		mockMvc.perform(post("/api/v1/auth/forgot-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"nao-existe-%s@test.com"}
						""".formatted(UUID.randomUUID())))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").isNotEmpty());

		assertTrue(passwordResetMailer.sent.isEmpty());
	}

	@Test
	void forgotAndResetPasswordFlowRevokesRefreshTokensPreventsReuseAndAudits() throws Exception {
		String email = uniqueEmail("reset");
		AuthService.CoachRegistration reg = authService.registerCoach("Coach Reset", email, "SenhaInicial123");
		String oldRefreshToken = reg.tokens().refreshToken();

		mockMvc.perform(post("/api/v1/auth/forgot-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s"}
						""".formatted(email)))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").isNotEmpty());

		assertEquals(1, passwordResetMailer.sent.size());
		String rawToken = passwordResetMailer.sent.get(0).token();
		assertNotNull(rawToken);
		String expectedHash = PasswordResetService.hash(rawToken);
		assertNotEquals(rawToken, expectedHash);
		assertTrue(resetTokenRepository.findByTokenHash(expectedHash).isPresent());

		// Redefinir senha com o token emitido
		mockMvc.perform(post("/api/v1/auth/reset-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"token":"%s","newPassword":"NovaSenhaForte456"}
						""".formatted(rawToken)))
				.andExpect(status().isNoContent());

		// Reuso do mesmo token deve falhar com 400
		mockMvc.perform(post("/api/v1/auth/reset-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"token":"%s","newPassword":"OutraSenha789"}
						""".formatted(rawToken)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PASSWORD_RESET_TOKEN"));

		// Refresh token anterior deve estar revogado
		mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"refreshToken":"%s"}
						""".formatted(oldRefreshToken)))
				.andExpect(status().isUnauthorized());

		// Login com senha antiga falha; com a nova funciona
		mockMvc.perform(post("/api/v1/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s","password":"SenhaInicial123"}
						""".formatted(email)))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/v1/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s","password":"NovaSenhaForte456"}
						""".formatted(email)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty());

		// Auditoria: PASSWORD_RESET_REQUESTED e PASSWORD_CHANGED
		List<AuditLog> logs = auditService.findByAggregate(reg.userId());
		assertTrue(logs.stream().anyMatch(l -> "PASSWORD_RESET_REQUESTED".equals(l.getEventType())));
		assertTrue(logs.stream().anyMatch(l -> "PASSWORD_CHANGED".equals(l.getEventType())));
	}

	@Test
	void expiredResetTokenIsRejected() throws Exception {
		String email = uniqueEmail("expired");
		AuthService.CoachRegistration reg = authService.registerCoach("Coach Expired", email, "SenhaInicial123");
		String rawToken = "expired-token-" + UUID.randomUUID();
		Instant pastCreated = Instant.now().minus(2, ChronoUnit.HOURS);
		Instant pastExpiry = Instant.now().minus(1, ChronoUnit.HOURS);
		PasswordResetToken expired = PasswordResetToken.reconstitute(
				UUID.randomUUID(),
				reg.userId(),
				PasswordResetService.hash(rawToken),
				pastExpiry,
				null,
				null,
				pastCreated);
		resetTokenRepository.save(expired);

		mockMvc.perform(post("/api/v1/auth/reset-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"token":"%s","newPassword":"NovaSenhaForte456"}
						""".formatted(rawToken)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PASSWORD_RESET_TOKEN"));
	}

	@Test
	void changePasswordRequiresAuthValidatesCurrentPasswordRevokesRefreshTokensAndAudits() throws Exception {
		String email = uniqueEmail("change");
		AuthService.CoachRegistration reg = authService.registerCoach("Coach Change", email, "SenhaAtual123");
		String accessToken = reg.tokens().accessToken();
		String oldRefreshToken = reg.tokens().refreshToken();

		// Sem autenticação -> 401
		mockMvc.perform(post("/api/v1/auth/change-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"currentPassword":"SenhaAtual123","newPassword":"NovaSenhaSegura456"}
						"""))
				.andExpect(status().isUnauthorized());

		// Senha atual incorreta -> 400
		mockMvc.perform(post("/api/v1/auth/change-password")
				.header("Authorization", "Bearer " + accessToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"currentPassword":"SenhaErrada999","newPassword":"NovaSenhaSegura456"}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));

		// Troca válida -> 204
		mockMvc.perform(post("/api/v1/auth/change-password")
				.header("Authorization", "Bearer " + accessToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"currentPassword":"SenhaAtual123","newPassword":"NovaSenhaSegura456"}
						"""))
				.andExpect(status().isNoContent());

		// Refresh token anterior revogado
		mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"refreshToken":"%s"}
						""".formatted(oldRefreshToken)))
				.andExpect(status().isUnauthorized());

		// Login com nova senha funciona
		mockMvc.perform(post("/api/v1/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s","password":"NovaSenhaSegura456"}
						""".formatted(email)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty());

		// Auditoria PASSWORD_CHANGED
		List<AuditLog> logs = auditService.findByAggregate(reg.userId());
		long passwordChangedCount = logs.stream()
				.filter(l -> "PASSWORD_CHANGED".equals(l.getEventType()))
				.count();
		assertEquals(1L, passwordChangedCount);
	}
}
