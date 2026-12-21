package com.fitness.procoach.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fitness.procoach.ProcoachApplication;
import com.fitness.procoach.TestcontainersConfiguration;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.audit.domain.AuditLog;
import com.fitness.procoach.security.application.AuthRateLimiter;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.application.InvalidPasswordException;
import com.fitness.procoach.security.application.LoginAttemptTracker;
import com.fitness.procoach.security.application.PasswordPolicy;
import com.jayway.jsonpath.JsonPath;

/**
 * Testes de hardening de autenticação (issue #145): rate limiting, lockout
 * progressivo, auditoria de falhas de login, rotação de refresh token com
 * detecção de reuso, logout, GET /api/v1/auth/me e limite de 72 bytes UTF-8
 * para BCrypt.
 */
@SpringBootTest(classes = ProcoachApplication.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = {
		"procoach.security.rate-limit.enabled=true",
		"procoach.security.rate-limit.max-requests=4",
		"procoach.security.rate-limit.window=PT1M",
		"procoach.security.lockout.enabled=true",
		"procoach.security.lockout.max-attempts=3",
		"procoach.security.lockout.initial-duration=PT1M",
		"procoach.security.lockout.max-duration=PT10M"
})
class AuthHardeningTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthService authService;

	@Autowired
	private AuthRateLimiter rateLimiter;

	@Autowired
	private LoginAttemptTracker loginAttemptTracker;

	@Autowired
	private AuditService auditService;

	@BeforeEach
	void resetLimiters() {
		rateLimiter.reset();
		loginAttemptTracker.reset();
	}

	private static String uniqueEmail(String prefix) {
		return prefix + "-" + UUID.randomUUID() + "@test.com";
	}

	@Test
	void rateLimitsPublicLoginAndInviteEndpoints() throws Exception {
		String ip = "203.0.113.10";
		for (int i = 0; i < 4; i++) {
			mockMvc.perform(get("/api/v1/auth/invites/token-inexistente")
					.header("X-Forwarded-For", ip))
					.andExpect(status().isNotFound());
		}
		mockMvc.perform(get("/api/v1/auth/invites/token-inexistente")
				.header("X-Forwarded-For", ip))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.code").value("RATE_LIMITED"));

		String coachIp = "203.0.113.11";
		for (int i = 0; i < 4; i++) {
			mockMvc.perform(get("/api/v1/auth/coach-invites/token-inexistente")
					.header("X-Forwarded-For", coachIp))
					.andExpect(status().isNotFound());
		}
		mockMvc.perform(get("/api/v1/auth/coach-invites/token-inexistente")
				.header("X-Forwarded-For", coachIp))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.code").value("RATE_LIMITED"));
	}

	@Test
	void locksAccountAfterConsecutiveFailuresAndAuditsWithoutPassword() throws Exception {
		String email = uniqueEmail("lockout");
		AuthService.CoachRegistration reg = authService.registerCoach("Coach Lockout", email, "SenhaForte1!");
		String wrongPassword = "SenhaErradaSuperSecreta999!";

		// 3 falhas consecutivas (usando IPs distintos para testar lockout sem bater no rate limit por IP)
		for (int i = 1; i <= 3; i++) {
			mockMvc.perform(post("/api/v1/auth/login")
					.header("X-Forwarded-For", "198.51.100." + i)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"email": "%s", "password": "%s"}
							""".formatted(email, wrongPassword)))
					.andExpect(status().isUnauthorized());
		}

		// 4a tentativa bloqueada com 429 ACCOUNT_LOCKED mesmo com a senha correta
		mockMvc.perform(post("/api/v1/auth/login")
				.header("X-Forwarded-For", "198.51.100.4")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "%s", "password": "SenhaForte1!"}
						""".formatted(email)))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));

		// Verifica AuditLog USER_LOGIN_FAILED persistido e sem senha
		List<AuditLog> failedLogs = auditService.findByAggregate(reg.userId()).stream()
				.filter(log -> "USER_LOGIN_FAILED".equals(log.getEventType()))
				.toList();
		assertEquals(3, failedLogs.size());
		for (AuditLog log : failedLogs) {
			assertFalse(log.getData().contains(wrongPassword), "AuditLog nunca deve conter a senha");
			assertTrue(log.getData().contains("INVALID_PASSWORD"));
		}
	}

	@Test
	void rotatesRefreshTokenAndRevokesFamilyOnReuse() throws Exception {
		String email = uniqueEmail("rotate");
		authService.registerCoach("Coach Rotate", email, "SenhaForte1!");

		MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
				.header("X-Forwarded-For", "198.51.100.20")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "%s", "password": "SenhaForte1!"}
						""".formatted(email)))
				.andExpect(status().isOk())
				.andReturn();
		String refresh1 = JsonPath.read(loginRes.getResponse().getContentAsString(), "$.refreshToken");

		// Primeira rotação: refresh1 -> refresh2
		MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"refreshToken": "%s"}
						""".formatted(refresh1)))
				.andExpect(status().isOk())
				.andReturn();
		String refresh2 = JsonPath.read(refreshRes.getResponse().getContentAsString(), "$.refreshToken");

		// Reuso do refresh1 já usado -> 401 e revoga toda a família
		mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"refreshToken": "%s"}
						""".formatted(refresh1)))
				.andExpect(status().isUnauthorized());

		// refresh2 (da mesma família) também foi revogado!
		mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"refreshToken": "%s"}
						""".formatted(refresh2)))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void logoutRevokesRefreshToken() throws Exception {
		String email = uniqueEmail("logout");
		AuthService.CoachRegistration reg = authService.registerCoach("Coach Logout", email, "SenhaForte1!");
		String refreshToken = reg.tokens().refreshToken();

		mockMvc.perform(post("/api/v1/auth/logout")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"refreshToken": "%s"}
						""".formatted(refreshToken)))
				.andExpect(status().isNoContent());

		mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"refreshToken": "%s"}
						""".formatted(refreshToken)))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void meReturnsCurrentUserProfileForCoachAndBlocksUnauthenticated() throws Exception {
		mockMvc.perform(get("/api/v1/auth/me"))
				.andExpect(status().isUnauthorized());

		String email = uniqueEmail("me-coach");
		AuthService.CoachRegistration reg = authService.registerCoach("Coach Me", email, "SenhaForte1!");

		mockMvc.perform(get("/api/v1/auth/me")
				.header("Authorization", "Bearer " + reg.tokens().accessToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.userId").value(reg.userId().toString()))
				.andExpect(jsonPath("$.email").value(email))
				.andExpect(jsonPath("$.role").value("COACH"))
				.andExpect(jsonPath("$.coachId").isNotEmpty())
				.andExpect(jsonPath("$.athleteId").doesNotExist())
				.andExpect(jsonPath("$.active").value(true));
	}

	@Test
	void validatesBcrypt72Utf8ByteLimit() {
		// 72 bytes ASCII -> válido
		PasswordPolicy.validateBcryptLimit("a".repeat(72));

		// 37 caracteres 'ç' = 74 bytes UTF-8 (> 72 bytes, embora < 72 chars!) -> inválido
		String multiByte = "ç".repeat(37);
		assertThrows(InvalidPasswordException.class, () -> PasswordPolicy.validateBcryptLimit(multiByte));
		assertThrows(InvalidPasswordException.class,
				() -> authService.registerCoach("Coach", uniqueEmail("bcrypt"), multiByte));
	}
}
