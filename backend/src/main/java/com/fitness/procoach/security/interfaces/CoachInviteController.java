package com.fitness.procoach.security.interfaces;

import com.fitness.procoach.security.application.AuthRateLimiter;
import com.fitness.procoach.security.application.CoachInviteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Convite do coach (primeira credencial): o admin cria o coach com acesso
 * pendente e o coach consulta e aceita o link sem estar autenticado (o token do
 * convite é a credencial). T-103/US-043.
 */
@Tag(name = "Coach invite",
		description = "Onboarding do coach: link de uso único (7 dias) para o coach definir a própria senha.")
@RestController
@RequestMapping("/api/v1/auth/coach-invites")
public class CoachInviteController {

	private final CoachInviteService inviteService;
	private final AuthRateLimiter rateLimiter;

	public CoachInviteController(CoachInviteService inviteService, AuthRateLimiter rateLimiter) {
		this.inviteService = inviteService;
		this.rateLimiter = rateLimiter;
	}

	@Operation(summary = "Consultar convite do coach",
			description = "Público: devolve nome do coach e e-mail do convite para a tela de aceite. "
					+ "404 genérico para convite inexistente, expirado, revogado ou já usado.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Convite válido"),
			@ApiResponse(responseCode = "404", description = "Convite inválido ou expirado") })
	@GetMapping("/{token}")
	public CoachInvitePreviewResponse preview(@PathVariable String token, HttpServletRequest httpRequest) {
		rateLimiter.checkAllowed("coach-invite-preview:ip:" + ClientIpResolver.resolve(httpRequest));
		CoachInviteService.InvitePreview preview = inviteService.preview(token);
		return new CoachInvitePreviewResponse(preview.coachName(), preview.email(), preview.expiresAt());
	}

	@Operation(summary = "Aceitar convite do coach",
			description = "Público: grava a senha escolhida na credencial pendente, habilita o login, consome o "
					+ "convite e devolve a sessão autenticada do coach.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Senha definida; sessão aberta"),
			@ApiResponse(responseCode = "400", description = "Senha inválida"),
			@ApiResponse(responseCode = "404", description = "Convite inválido ou expirado"),
			@ApiResponse(responseCode = "429", description = "Limite de taxa atingido") })
	@PostMapping("/{token}/accept")
	public TokenResponse accept(@PathVariable String token, @Valid @RequestBody AcceptCoachInviteRequest request,
			HttpServletRequest httpRequest) {
		rateLimiter.checkAllowed("coach-invite-accept:ip:" + ClientIpResolver.resolve(httpRequest));
		return TokenResponse.from(inviteService.accept(token, request.password()));
	}
}
