package com.fitness.procoach.training.interfaces.rest;

import java.util.List;
import jakarta.validation.Valid;
import java.util.UUID;

import com.fitness.procoach.athlete.application.AthleteAccessService;
import com.fitness.procoach.coach.application.CoachApplicationService;
import com.fitness.procoach.security.application.CoachAthleteAccessGuard;
import com.fitness.procoach.training.application.CreateTrainingPlanUseCase;
import com.fitness.procoach.training.application.CreateTrainingPlanVersionUseCase;
import com.fitness.procoach.training.application.GenerateWeeklyTrainingsUseCase;
import com.fitness.procoach.training.application.SoftDeleteTrainingPlanUseCase;
import com.fitness.procoach.training.application.TrainingQueryService;
import com.fitness.procoach.training.application.TransitionTrainingPlanStatusUseCase;
import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.model.TrainingPlan;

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

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Training",
		description = "Periodizações, planos de treino e treinos (US-010/011/012). Planos seguem a mesma regra "
				+ "inegociável de nunca sobrescrever: alterações geram uma nova versão encadeada e exclusões são "
				+ "sempre soft-delete.")
@RestController
@RequestMapping("/api/v1/training/plans")
public class TrainingPlanController {

	private final CreateTrainingPlanUseCase createTrainingPlanUseCase;

	private final CreateTrainingPlanVersionUseCase createVersionUseCase;

	private final TransitionTrainingPlanStatusUseCase transitionStatusUseCase;

	private final SoftDeleteTrainingPlanUseCase softDeleteUseCase;

	private final GenerateWeeklyTrainingsUseCase generateWeeklyTrainingsUseCase;

	private final TrainingQueryService queryService;

	private final CoachApplicationService coachService;

	private final AthleteAccessService athleteAccessService;

	private final CoachAthleteAccessGuard coachAthleteGuard;

	public TrainingPlanController(CreateTrainingPlanUseCase createTrainingPlanUseCase,
			CreateTrainingPlanVersionUseCase createVersionUseCase,
			TransitionTrainingPlanStatusUseCase transitionStatusUseCase,
			SoftDeleteTrainingPlanUseCase softDeleteUseCase,
			GenerateWeeklyTrainingsUseCase generateWeeklyTrainingsUseCase,
			TrainingQueryService queryService,
			CoachApplicationService coachService, AthleteAccessService athleteAccessService,
			CoachAthleteAccessGuard coachAthleteGuard) {
		this.createTrainingPlanUseCase = createTrainingPlanUseCase;
		this.createVersionUseCase = createVersionUseCase;
		this.transitionStatusUseCase = transitionStatusUseCase;
		this.softDeleteUseCase = softDeleteUseCase;
		this.generateWeeklyTrainingsUseCase = generateWeeklyTrainingsUseCase;
		this.queryService = queryService;
		this.coachService = coachService;
		this.athleteAccessService = athleteAccessService;
		this.coachAthleteGuard = coachAthleteGuard;
	}

	@Operation(summary = "Criar plano de treino (v1)",
			description = "Cria a primeira versão (v1) de um plano de treino do atleta. Retorna 201 Created. "
					+ "Atenção: o plano nunca é sobrescrito — alterações posteriores devem gerar uma nova versão "
					+ "(POST /{id}/versions).")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Plano de treino criado com sucesso"),
			@ApiResponse(responseCode = "400", description = "Dados inválidos") })
	// T-009/US-037: somente o coach gerencia protocolos.
	@PreAuthorize("hasRole('COACH')")
	@PostMapping
	public ResponseEntity<TrainingPlanResponse> create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody CreateTrainingPlanRequest request) {
		// T-058: o coachId nunca vem do request — é resolvido server-side a partir
		// do usuário autenticado (subject do JWT) na camada de aplicação.
		TrainingPlan plan = this.createTrainingPlanUseCase.execute(request.athleteId(),
				UUID.fromString(jwt.getSubject()), request.periodizationId(), request.name(), request.description());
		return ResponseEntity.status(HttpStatus.CREATED).body(TrainingPlanResponse.from(plan));
	}

	@Operation(summary = "Buscar plano de treino por id",
			description = "Retorna uma versão específica do plano. Versões anteriores são imutáveis e nunca "
					+ "sobrescritas.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Plano encontrado"),
			@ApiResponse(responseCode = "404", description = "Plano não encontrado") })
	// T-009/T-010: acesso direto por id é restrito ao coach — o atleta usa os
	// endpoints /athlete/{athleteId} (ancorados no claim do JWT).
	// T-058 (anti-IDOR): o coach só acessa plano de atleta da própria carteira —
	// o id de um recurso de outro coach resulta em 404 (a guarda da camada de
	// aplicação lança AthleteNotFoundException).
	@PreAuthorize("hasRole('COACH')")
	@GetMapping("/{id}")
	public ResponseEntity<TrainingPlanResponse> findById(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Identificador do plano") @PathVariable UUID id) {
		return this.queryService.findTrainingPlanById(id, UUID.fromString(jwt.getSubject()))
			.map(tp -> ResponseEntity.ok(TrainingPlanResponse.from(tp)))
			.orElse(ResponseEntity.notFound().build());
	}

	@Operation(summary = "Listar planos do atleta",
			description = "Lista todas as versões de planos de treino de um atleta. O atleta só consulta os "
					+ "próprios dados (claim athleteId do JWT — US-038).")
	@ApiResponse(responseCode = "200", description = "Lista retornada com sucesso")
	// T-010/US-038: atleta só consulta os próprios dados (claim athleteId do JWT).
	// T-058: coach só consulta atletas da própria carteira.
	@PreAuthorize("@athleteGuard.canAccess(authentication, #athleteId)")
	@GetMapping("/athlete/{athleteId}")
	public ResponseEntity<List<TrainingPlanResponse>> findByAthlete(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Identificador do atleta") @PathVariable UUID athleteId) {
		coachAthleteGuard.requireCoachOwnsAthlete(jwt, athleteId);
		List<TrainingPlanResponse> result = this.queryService.findTrainingPlansByAthlete(athleteId, CoachAthleteAccessGuard.isAthlete(jwt))
			.stream()
			.map(TrainingPlanResponse::from)
			.toList();
		return ResponseEntity.ok(result);
	}

	@Operation(summary = "Versão mais recente do plano do atleta",
			description = "Retorna a versão mais recente do plano de treino do atleta. O atleta só consulta os "
					+ "próprios dados (claim athleteId do JWT — US-038).")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Versão mais recente retornada"),
			@ApiResponse(responseCode = "404", description = "Nenhum plano encontrado para o atleta") })
	// T-010/US-038: atleta só consulta os próprios dados (claim athleteId do JWT).
	// T-058: coach só consulta atletas da própria carteira.
	@PreAuthorize("@athleteGuard.canAccess(authentication, #athleteId)")
	@GetMapping("/athlete/{athleteId}/latest")
	public ResponseEntity<TrainingPlanResponse> findLatestVersion(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Identificador do atleta") @PathVariable UUID athleteId) {
		coachAthleteGuard.requireCoachOwnsAthlete(jwt, athleteId);
		return this.queryService.findLatestPlanVersion(athleteId, CoachAthleteAccessGuard.isAthlete(jwt))
			.map(tp -> ResponseEntity.ok(TrainingPlanResponse.from(tp)))
			.orElse(ResponseEntity.notFound().build());
	}

	@Operation(summary = "Criar nova versão do plano",
			description = "Fluxo de versionamento sem sobrescrita: cria uma nova versão (vN+1) do plano a partir "
					+ "da versão {id}, que permanece intacta e passa a ser somente leitura. A nova versão mantém "
					+ "referência à anterior (previousVersionId), formando o histórico encadeado. Retorna 201 "
					+ "Created.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Nova versão criada com sucesso"),
			@ApiResponse(responseCode = "404", description = "Plano não encontrado"),
			@ApiResponse(responseCode = "409", description = "Versão de origem não permite edição (ex.: arquivada)") })
	// T-009/US-037: somente o coach gerencia protocolos.
	// T-058 (anti-IDOR): o coach só cria versões de planos de atleta da própria
	// carteira — o id de um plano de outro coach resulta em 404.
	@PreAuthorize("hasRole('COACH')")
	@PostMapping("/{id}/versions")
	public ResponseEntity<TrainingPlanResponse> createNewVersion(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Identificador da versão de origem do plano") @PathVariable UUID id,
			@Valid @RequestBody CreateTrainingPlanVersionRequest request) {
		TrainingPlan newVersion = this.createVersionUseCase.execute(id, UUID.fromString(jwt.getSubject()),
				request.newName(), request.newDescription(), request.shouldCopySessions());
		return ResponseEntity.status(HttpStatus.CREATED).body(TrainingPlanResponse.from(newVersion));
	}

	@Operation(summary = "Transicionar status do plano",
			description = "Avança o plano no fluxo DRAFT → IN_REVIEW → ACTIVE → FINISHED. Transições inválidas "
					+ "são rejeitadas com 409 Conflict.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Status alterado com sucesso"),
			@ApiResponse(responseCode = "404", description = "Plano não encontrado"),
			@ApiResponse(responseCode = "409", description = "Transição de status não permitida") })
	// T-009/US-037: somente o coach gerencia protocolos.
	// T-058 (anti-IDOR): o coach só transiciona planos de atleta da própria
	// carteira — o id de um plano de outro coach resulta em 404.
	@PreAuthorize("hasRole('COACH')")
	@PostMapping("/{id}/transition")
	public ResponseEntity<TrainingPlanResponse> transitionStatus(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Identificador do plano") @PathVariable UUID id,
			@Valid @RequestBody TransitionStatusRequest request) {
		TrainingPlan plan = this.transitionStatusUseCase.execute(id, UUID.fromString(jwt.getSubject()),
				request.targetStatus());
		return ResponseEntity.ok(TrainingPlanResponse.from(plan));
	}

	@Operation(summary = "Remover plano (soft-delete)",
			description = "Exclusão lógica do plano de treino: o registro é apenas marcado como excluído e nunca "
					+ "removido fisicamente do banco.")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Plano removido (soft-delete)"),
			@ApiResponse(responseCode = "404", description = "Plano não encontrado") })
	// T-009/US-037: somente o coach gerencia protocolos.
	// T-058 (anti-IDOR): o coach só remove planos de atleta da própria carteira —
	// o id de um plano de outro coach resulta em 404.
	@PreAuthorize("hasRole('COACH')")
	@DeleteMapping("/{id}")
	public ResponseEntity<Void> softDelete(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Identificador do plano") @PathVariable UUID id) {
		this.softDeleteUseCase.execute(id, UUID.fromString(jwt.getSubject()));
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "Gerar semanas de treino a partir das sessões-template",
			description = "Instancia automaticamente as sessões-template do plano para o intervalo de semanas "
					+ "solicitado (ou para todas as semanas da periodização). Idempotente: não sobrescreve sessões "
					+ "já existentes (T-119).")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Semanas geradas com sucesso"),
			@ApiResponse(responseCode = "400", description = "Intervalo de semanas inválido"),
			@ApiResponse(responseCode = "404", description = "Plano não encontrado"),
			@ApiResponse(responseCode = "409", description = "Plano finalizado ou sem sessões-template") })
	@PreAuthorize("hasRole('COACH')")
	@PostMapping("/{id}/generate-weeks")
	public ResponseEntity<List<TrainingResponse>> generateWeeks(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Identificador da versão do plano") @PathVariable UUID id,
			@Valid @RequestBody(required = false) GenerateWeeklyTrainingsRequest request) {
		Integer fromWeek = request != null ? request.fromWeek() : null;
		Integer toWeek = request != null ? request.toWeek() : null;
		List<Training> generated = this.generateWeeklyTrainingsUseCase.execute(id, UUID.fromString(jwt.getSubject()),
				fromWeek, toWeek);
		var statuses = this.queryService.exerciseVersionStatuses(generated);
		List<TrainingResponse> responses = generated.stream()
			.map(t -> TrainingResponse.from(t, statuses))
			.toList();
		return ResponseEntity.status(HttpStatus.CREATED).body(responses);
	}

	@Operation(summary = "Volume semanal por grupo muscular",
			description = "Calcula e retorna as séries efetivas semanais agrupadas por grupo muscular para a versão "
					+ "do plano informada (T-120).")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Volume semanal calculado com sucesso"),
			@ApiResponse(responseCode = "404", description = "Plano não encontrado") })
	@PreAuthorize("hasRole('COACH')")
	@GetMapping("/{id}/weekly-volume")
	public ResponseEntity<WeeklyVolumeResponse> weeklyVolume(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Identificador da versão do plano") @PathVariable UUID id,
			@Parameter(description = "Semana específica (opcional; usa a primeira semana disponível quando omitida)")
			@RequestParam(required = false) Integer weekNumber) {
		if (this.queryService.findTrainingPlanById(id, UUID.fromString(jwt.getSubject())).isEmpty()) {
			return ResponseEntity.notFound().build();
		}
		TrainingQueryService.WeeklyVolumeSummary summary = this.queryService.calculateWeeklyVolume(id, weekNumber);
		return ResponseEntity.ok(WeeklyVolumeResponse.from(summary));
	}
}
