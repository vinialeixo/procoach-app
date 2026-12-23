package com.fitness.procoach.security.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fitness.procoach.audit.application.AuditData;
import com.fitness.procoach.audit.application.AuditService;
import com.fitness.procoach.security.domain.PasswordResetToken;
import com.fitness.procoach.security.domain.PasswordResetTokenRepository;
import com.fitness.procoach.security.domain.RefreshTokenRepository;
import com.fitness.procoach.security.domain.User;
import com.fitness.procoach.security.domain.UserRepository;

/**
 * Fluxo de recuperação e troca de senha (issue #146):
 * <ul>
 *   <li>{@link #requestPasswordReset(String)}: gera token de uso único (SHA-256
 *   armazenado no banco, TTL de 45 min), envia e-mail quando SMTP está
 *   habilitado e nunca revela se o e-mail existe;</li>
 *   <li>{@link #resetPassword(String, String)}: valida token, aplica
 *   {@link PasswordPolicy}, atualiza senha, revoga todos os refresh tokens do
 *   usuário e audita {@code PASSWORD_CHANGED};</li>
 *   <li>{@link #changePassword(UUID, String, String)}: troca autenticada
 *   validando a senha atual, revogando refresh tokens anteriores e auditando
 *   {@code PASSWORD_CHANGED}.</li>
 * </ul>
 */
@Service
public class PasswordResetService {

	/** Validade do token de recuperação (dentro da faixa 30–60 min). */
	public static final Duration TTL = Duration.ofMinutes(45);

	private static final int MIN_PASSWORD_LENGTH = 8;
	private static final SecureRandom RANDOM = new SecureRandom();

	private final UserRepository users;
	private final PasswordResetTokenRepository resetTokens;
	private final RefreshTokenRepository refreshTokens;
	private final PasswordEncoder passwordEncoder;
	private final AuditService auditService;
	private final PasswordResetMailer mailer;

	public PasswordResetService(UserRepository users, PasswordResetTokenRepository resetTokens,
			RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder, AuditService auditService,
			PasswordResetMailer mailer) {
		this.users = users;
		this.resetTokens = resetTokens;
		this.refreshTokens = refreshTokens;
		this.passwordEncoder = passwordEncoder;
		this.auditService = auditService;
		this.mailer = mailer;
	}

	/**
	 * Solicita recuperação de senha para o e-mail informado. Retorna sempre sem
	 * erro para e-mails inexistentes ou contas desabilitadas (anti-enumeração).
	 */
	@Transactional
	public void requestPasswordReset(String email) {
		if (email == null || email.isBlank()) {
			return;
		}
		Optional<User> candidate = users.findByEmail(email.trim());
		if (candidate.isEmpty() || !candidate.get().isEnabled()) {
			return;
		}
		User user = candidate.get();
		Instant now = Instant.now();
		revokeOpenTokens(user.getId(), now);

		String rawToken = newToken();
		Instant expiresAt = now.plus(TTL);
		PasswordResetToken resetToken = PasswordResetToken.create(user.getId(), hash(rawToken), now, expiresAt);
		resetTokens.save(resetToken);

		auditService.record("User", user.getId(), user.getAthleteId(), "PASSWORD_RESET_REQUESTED", user.getId(),
				AuditData.of("expiresAt", expiresAt));

		if (mailer.available()) {
			mailer.send(new PasswordResetMailer.ResetEmail(user.getId(), user.getEmail(), rawToken, expiresAt));
		}
	}

	/**
	 * Redefine a senha usando um token de uso único válido. Revoga todos os
	 * refresh tokens do usuário e registra {@code PASSWORD_CHANGED}.
	 */
	@Transactional
	public void resetPassword(String rawToken, String newPassword) {
		validateNewPassword(newPassword);
		if (rawToken == null || rawToken.isBlank()) {
			throw new InvalidPasswordResetTokenException();
		}
		Instant now = Instant.now();
		PasswordResetToken resetToken = resetTokens.findByTokenHashForUpdate(hash(rawToken.trim()))
				.filter(t -> t.isUsable(now))
				.orElseThrow(InvalidPasswordResetTokenException::new);

		User user = users.findById(resetToken.getUserId())
				.filter(User::isEnabled)
				.orElseThrow(InvalidPasswordResetTokenException::new);

		user.changePassword(passwordEncoder.encode(newPassword));
		users.save(user);

		resetToken.markUsed(now);
		resetTokens.save(resetToken);

		refreshTokens.revokeAllByUserId(user.getId(), now);

		auditService.record("User", user.getId(), user.getAthleteId(), "PASSWORD_CHANGED", user.getId(),
				AuditData.of("method", "password_reset"));
	}

	/**
	 * Troca autenticada da própria senha: exige a senha atual, aplica
	 * {@link PasswordPolicy}, revoga refresh tokens anteriores e audita
	 * {@code PASSWORD_CHANGED}.
	 */
	@Transactional
	public void changePassword(UUID userId, String currentPassword, String newPassword) {
		User user = users.findById(userId)
				.filter(User::isEnabled)
				.orElseThrow(() -> new InvalidTokenException("Usuário não encontrado ou desabilitado"));

		if (currentPassword == null
				|| currentPassword.getBytes(StandardCharsets.UTF_8).length > PasswordPolicy.BCRYPT_MAX_UTF8_BYTES
				|| !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
			throw new InvalidPasswordException("Senha atual incorreta");
		}
		validateNewPassword(newPassword);
		if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
			throw new InvalidPasswordException("A nova senha deve ser diferente da senha atual");
		}

		Instant now = Instant.now();
		user.changePassword(passwordEncoder.encode(newPassword));
		users.save(user);

		refreshTokens.revokeAllByUserId(user.getId(), now);

		auditService.record("User", user.getId(), user.getAthleteId(), "PASSWORD_CHANGED", user.getId(),
				AuditData.of("method", "self_change"));
	}

	private void revokeOpenTokens(UUID userId, Instant now) {
		for (PasswordResetToken open : resetTokens.findOpenByUserId(userId)) {
			open.revoke(now);
			resetTokens.save(open);
		}
	}

	private static void validateNewPassword(String rawPassword) {
		if (rawPassword == null || rawPassword.length() < MIN_PASSWORD_LENGTH) {
			throw new InvalidPasswordException("A senha deve ter no mínimo 8 caracteres");
		}
		PasswordPolicy.validateBcryptLimit(rawPassword);
	}

	private static String newToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	public static String hash(String token) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 indisponível", e);
		}
	}
}
