package com.fitness.procoach.admin.interfaces;

import com.fitness.procoach.admin.application.AdminCoachService;
import com.fitness.procoach.admin.application.AdminCoachService.AdminAthleteItem;
import com.fitness.procoach.admin.application.AdminCoachService.AdminCoachDetail;
import com.fitness.procoach.admin.application.AdminCoachService.AdminCoachList;
import com.fitness.procoach.admin.application.AdminCoachService.AdminSummary;
import com.fitness.procoach.coach.domain.CoachStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
}
