package com.fitness.procoach.admin.interfaces;

import com.fitness.procoach.admin.application.AdminCoachService;
import com.fitness.procoach.admin.application.AdminCoachService.AdminAthleteItem;
import com.fitness.procoach.admin.application.AdminCoachService.AdminCoachDetail;
import com.fitness.procoach.admin.application.AdminCoachService.AdminCoachList;
import com.fitness.procoach.admin.application.AdminCoachService.AdminSummary;
import com.fitness.procoach.admin.application.AdminCoachService.CreatedCoach;
import com.fitness.procoach.coach.application.CoachApplicationService.CoachSummary;
import com.fitness.procoach.coach.domain.CoachStatus;
import com.fitness.procoach.security.application.CoachInviteService.CreatedInvite;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API de leitura do painel administrativo (T-104/US-043). Exclusiva de
 * {@code ROLE_ADMIN} — coach e atleta recebem 403. Nunca expõe conteúdo
 * clínico (dieta, treino ou avaliação).
 */
@Tag(name = "Admin coaches", description = "Consulta administrativa de coaches e atletas (T-104/US-043).")
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCoachController {

	private final AdminCoachService service;

	public AdminCoachController(AdminCoachService service) {
		this.service = service;
	}

	@Operation(summary = "KPIs do painel",
			description = "Coaches por status, convites pendentes, atletas ativos e administradores.")
	@ApiResponses({ @ApiResponse(responseCode = "200", description = "Resumo"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN") })
	@GetMapping("/summary")
	public AdminSummary summary() {
		return service.summary();
	}

	@Operation(summary = "Listar coaches",
			description = "Lista com nome, e-mail, status, contagem de atletas e estado de acesso. "
					+ "Arquivados (CANCELLED) só aparecem com includeArchived=true.")
	@ApiResponses({ @ApiResponse(responseCode = "200", description = "Lista de coaches"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN") })
	@GetMapping("/coaches")
	public AdminCoachList list(@RequestParam(required = false) CoachStatus status,
			@RequestParam(required = false) String accessStatus,
			@RequestParam(required = false) String search,
			@RequestParam(defaultValue = "false") boolean includeArchived) {
		return service.list(status, accessStatus, search, includeArchived);
	}

	@Operation(summary = "Detalhe do coach",
			description = "Detalhe com contagens por status de atleta. Coach arquivado responde 404.")
	@ApiResponses({ @ApiResponse(responseCode = "200", description = "Detalhe do coach"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN"),
			@ApiResponse(responseCode = "404", description = "Coach inexistente ou arquivado") })
	@GetMapping("/coaches/{coachId}")
	public AdminCoachDetail detail(@PathVariable UUID coachId) {
		return service.detail(coachId);
	}

	@Operation(summary = "Atletas do coach",
			description = "Visão operacional da carteira: identidade, status, objetivo, acesso e cadastro. "
					+ "Sem dieta, treino ou avaliação.")
	@ApiResponses({ @ApiResponse(responseCode = "200", description = "Atletas da carteira"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN"),
			@ApiResponse(responseCode = "404", description = "Coach inexistente ou arquivado") })
	@GetMapping("/coaches/{coachId}/athletes")
	public List<AdminAthleteItem> athletes(@PathVariable UUID coachId,
			@RequestParam(required = false) String status) {
		return service.athletes(coachId, status);
	}

	@Operation(summary = "Criar coach por convite",
			description = "Cria User desabilitado, Coach e convite de uso único (7 dias) na mesma transação. "
					+ "O token do convite só aparece nesta resposta. 409 para e-mail já cadastrado.")
	@ApiResponses({ @ApiResponse(responseCode = "201", description = "Coach criado e convite emitido"),
			@ApiResponse(responseCode = "400", description = "Nome/e-mail inválidos"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN"),
			@ApiResponse(responseCode = "409", description = "E-mail já cadastrado") })
	@PostMapping("/coaches")
	public ResponseEntity<CreateCoachResponse> create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody CreateCoachRequest request) {
		CreatedCoach created = service.createCoach(actor(jwt), request.name(), request.email());
		return ResponseEntity.status(HttpStatus.CREATED).body(CreateCoachResponse.from(created));
	}

	@Operation(summary = "Reenviar convite do coach",
			description = "Revoga o convite pendente e emite outro link de uso único (7 dias). "
					+ "409 quando não há convite pendente ou o coach já tem acesso.")
	@ApiResponses({ @ApiResponse(responseCode = "201", description = "Novo convite emitido"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN"),
			@ApiResponse(responseCode = "404", description = "Coach inexistente"),
			@ApiResponse(responseCode = "409", description = "Convite não está pendente") })
	@PostMapping("/coaches/{coachId}/invites/resend")
	public ResponseEntity<InviteCreatedResponse> resendInvite(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID coachId) {
		CreatedInvite invite = service.resendInvite(actor(jwt), coachId);
		return ResponseEntity.status(HttpStatus.CREATED).body(InviteCreatedResponse.from(invite));
	}

	@Operation(summary = "Revogar convite do coach",
			description = "Revoga o convite pendente e registra COACH_INVITE_REVOKED no audit log. "
					+ "409 quando não há convite pendente.")
	@ApiResponses({ @ApiResponse(responseCode = "204", description = "Convite revogado"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN"),
			@ApiResponse(responseCode = "404", description = "Coach inexistente"),
			@ApiResponse(responseCode = "409", description = "Convite não está pendente") })
	@DeleteMapping("/coaches/{coachId}/invites")
	public ResponseEntity<Void> revokeInvite(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID coachId) {
		service.revokeInvite(actor(jwt), coachId);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "Alterar status do coach",
			description = "SUSPENDED suspende, ACTIVE reativa e CANCELLED arquiva (soft-delete). "
					+ "Transições inválidas e arquivamento com atletas ativos respondem 409.")
	@ApiResponses({ @ApiResponse(responseCode = "200", description = "Status alterado"),
			@ApiResponse(responseCode = "400", description = "Status/motivo inválidos"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN"),
			@ApiResponse(responseCode = "404", description = "Coach inexistente"),
			@ApiResponse(responseCode = "409",
					description = "Transição inválida ou coach com atletas ativos") })
	@PostMapping("/coaches/{coachId}/status")
	public CoachSummary changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID coachId,
			@Valid @RequestBody ChangeCoachStatusRequest request) {
		return service.changeStatus(actor(jwt), coachId, request.status(), request.reason());
	}

	private static UUID actor(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	/** Resposta da criação: o token do convite só é devolvido aqui. */
	record CreateCoachResponse(UUID coachId, UUID userId, String name, String email, CoachStatus status,
			String accessStatus, InviteCreatedResponse invite) {

		static CreateCoachResponse from(CreatedCoach created) {
			return new CreateCoachResponse(created.coachId(), created.userId(), created.name(), created.email(),
					created.status(), "INVITE_PENDING",
					new InviteCreatedResponse(created.inviteToken(), created.inviteExpiresAt(), created.emailSent()));
		}
	}

	/** Convite emitido (criação/reenvio): token exposto uma única vez. */
	record InviteCreatedResponse(String token, Instant expiresAt, boolean emailSent) {

		static InviteCreatedResponse from(CreatedInvite invite) {
			return new InviteCreatedResponse(invite.token(), invite.expiresAt(), invite.emailSent());
		}
	}
}
