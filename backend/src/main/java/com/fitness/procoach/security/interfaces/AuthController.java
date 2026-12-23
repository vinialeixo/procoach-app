package com.fitness.procoach.security.interfaces;

import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fitness.procoach.security.application.AuthRateLimiter;
import com.fitness.procoach.security.application.AuthService;
import com.fitness.procoach.security.application.MfaSetupResult;
import com.fitness.procoach.security.application.PasswordResetService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * Autenticação do ProCoach (T-008/US-20): login em duas etapas
 * (e-mail/senha -> código TOTP quando o MFA está ativo), cadastro de coach,
 * ativação de MFA e renovação de token.
 */
@Tag(name = "Auth",
		description = "Autenticação com JWT + MFA (TOTP). Login em duas etapas: /login retorna o par de tokens "
				+ "ou um desafio de MFA (mfaRequired + challengeId) a ser resolvido em /mfa/verify.")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService authService;
	private final PasswordResetService passwordResetService;
	private final AuthRateLimiter rateLimiter;
	private final boolean mfaEnabled;

	public AuthController(AuthService authService, PasswordResetService passwordResetService,
			AuthRateLimiter rateLimiter, @Value("${procoach.security.mfa.enabled:false}") boolean mfaEnabled) {
		this.authService = authService;
		this.passwordResetService = passwordResetService;
		this.rateLimiter = rateLimiter;
		this.mfaEnabled = mfaEnabled;
	}

	/** Endpoints de MFA respondem 404 enquanto o recurso estiver desligado (backlog T-059). */
	private void requireMfaEnabled() {
		if (!mfaEnabled) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "MFA desabilitado");
		}
	}

	@Operation(summary = "Login (etapa 1)",
			description = "Valida e-mail ou username + senha. Se o MFA estiver ativo, retorna mfaRequired=true + "
					+ "challengeId (chamar /mfa/verify com o código do autenticador); senão, retorna o par de tokens.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Autenticado ou desafio de MFA emitido"),
			@ApiResponse(responseCode = "401", description = "Credenciais inválidas"),
			@ApiResponse(responseCode = "429", description = "Limite de taxa ou lockout temporário atingido") })
	@PostMapping("/login")
	public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
		rateLimiter.checkAllowed("login:ip:" + ClientIpResolver.resolve(httpRequest));
		return LoginResponse.from(authService.login(request.email(), request.password()));
	}

	@Operation(summary = "Iniciar ativação do MFA",
			description = "Gera o segredo TOTP e a otpauth:// URL (QR Code) para cadastro no aplicativo "
					+ "autenticador. Exige Bearer token válido; o MFA só é ativado em /mfa/setup/confirm.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Segredo gerado"),
			@ApiResponse(responseCode = "401", description = "Não autenticado"),
			@ApiResponse(responseCode = "409", description = "MFA já está ativo") })
	@PostMapping("/mfa/setup")
	public MfaSetupResponse startMfaSetup(@AuthenticationPrincipal Jwt jwt) {
		requireMfaEnabled();
		MfaSetupResult result = authService.startMfaSetup(UUID.fromString(jwt.getSubject()));
		return MfaSetupResponse.from(result);
	}

	@Operation(summary = "Confirmar ativação do MFA",
			description = "Valida o primeiro código de 6 dígitos do autenticador e ativa o MFA na conta. "
					+ "Exige Bearer token válido.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "MFA ativado"),
			@ApiResponse(responseCode = "400", description = "Código inválido"),
			@ApiResponse(responseCode = "401", description = "Não autenticado"),
			@ApiResponse(responseCode = "409", description = "MFA já está ativo") })
	@PostMapping("/mfa/setup/confirm")
	public Map<String, Boolean> confirmMfaSetup(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody MfaConfirmRequest request) {
		requireMfaEnabled();
		authService.confirmMfaSetup(UUID.fromString(jwt.getSubject()), request.code());
		return Map.of("confirmed", Boolean.TRUE);
	}

	@Operation(summary = "Verificar código MFA (etapa 2 do login)",
			description = "Valida o challengeId (emitido pelo /login) + código TOTP de 6 dígitos e retorna o par "
					+ "de tokens da sessão.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Autenticado"),
			@ApiResponse(responseCode = "400", description = "Código inválido"),
			@ApiResponse(responseCode = "401", description = "Desafio inválido ou expirado") })
	@PostMapping("/mfa/verify")
	public TokenResponse verifyMfa(@Valid @RequestBody MfaVerifyRequest request, HttpServletRequest httpRequest) {
		requireMfaEnabled();
		rateLimiter.checkAllowed("mfa:ip:" + ClientIpResolver.resolve(httpRequest));
		return TokenResponse.from(authService.verifyMfaLogin(request.challengeId(), request.code()));
	}

	@Operation(summary = "Renovar token",
			description = "Troca um refresh token válido por um novo par access + refresh token (rotação obrigatória).")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Tokens renovados"),
			@ApiResponse(responseCode = "401", description = "Refresh token inválido, expirado ou revogado") })
	@PostMapping("/refresh")
	public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
		return TokenResponse.from(authService.refresh(request.refreshToken()));
	}

	@Operation(summary = "Encerrar sessão (logout)",
			description = "Revoga o refresh token informado e toda a família de sessão associada.")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Sessão encerrada"),
			@ApiResponse(responseCode = "401", description = "Refresh token inválido") })
	@PostMapping("/logout")
	public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest request) {
		authService.logout(request.refreshToken());
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "Perfil do usuário autenticado",
			description = "Retorna usuário, papel principal, coachId/athleteId e status ativo.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Perfil retornado"),
			@ApiResponse(responseCode = "401", description = "Não autenticado") })
	@GetMapping("/me")
	public CurrentUserResponse me(@AuthenticationPrincipal Jwt jwt) {
		return CurrentUserResponse.from(authService.me(UUID.fromString(jwt.getSubject())));
	}

	@Operation(summary = "Solicitar recuperação de senha",
			description = "Gera token de uso único (TTL 45 min) e envia link por e-mail quando SMTP estiver "
					+ "habilitado. Responde sempre 202 com mensagem genérica para evitar enumeração de e-mails.")
	@ApiResponses({
			@ApiResponse(responseCode = "202", description = "Solicitação aceita"),
			@ApiResponse(responseCode = "400", description = "E-mail inválido"),
			@ApiResponse(responseCode = "429", description = "Limite de taxa atingido") })
	@PostMapping("/forgot-password")
	public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request,
			HttpServletRequest httpRequest) {
		rateLimiter.checkAllowed("forgot-password:ip:" + ClientIpResolver.resolve(httpRequest));
		passwordResetService.requestPasswordReset(request.email());
		return ResponseEntity.accepted().body(Map.of("message",
				"Se o e-mail estiver cadastrado, enviaremos instruções para redefinir sua senha."));
	}

	@Operation(summary = "Redefinir senha com token de recuperação",
			description = "Valida token de uso único (SHA-256), atualiza a senha, revoga refresh tokens anteriores "
					+ "e registra auditoria PASSWORD_CHANGED.")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Senha redefinida"),
			@ApiResponse(responseCode = "400", description = "Token inválido/expirado ou senha fora da política"),
			@ApiResponse(responseCode = "429", description = "Limite de taxa atingido") })
	@PostMapping("/reset-password")
	public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request,
			HttpServletRequest httpRequest) {
		rateLimiter.checkAllowed("reset-password:ip:" + ClientIpResolver.resolve(httpRequest));
		passwordResetService.resetPassword(request.token(), request.newPassword());
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "Trocar a própria senha (autenticado)",
			description = "Valida a senha atual, aplica política de senha, revoga refresh tokens anteriores e "
					+ "registra auditoria PASSWORD_CHANGED.")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Senha alterada"),
			@ApiResponse(responseCode = "400", description = "Senha atual incorreta ou nova senha inválida"),
			@ApiResponse(responseCode = "401", description = "Não autenticado") })
	@PostMapping("/change-password")
	public ResponseEntity<Void> changePassword(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody ChangeOwnPasswordRequest request) {
		passwordResetService.changePassword(UUID.fromString(jwt.getSubject()), request.currentPassword(),
				request.newPassword());
		return ResponseEntity.noContent().build();
	}
}
