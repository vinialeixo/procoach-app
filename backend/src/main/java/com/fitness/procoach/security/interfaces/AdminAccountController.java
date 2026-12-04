package com.fitness.procoach.security.interfaces;

import com.fitness.procoach.security.application.AdminAccountService;
import com.fitness.procoach.security.application.AdminAccountService.AdminSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gestão de contas de administrador (T-106/US-043). Exclusiva de
 * {@code ROLE_ADMIN}; o ator vem sempre do JWT, nunca do corpo. Senhas nunca
 * aparecem nas respostas.
 */
@Tag(name = "Admin accounts", description = "Criação de admins, troca da própria senha e reset (T-106/US-043).")
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAccountController {

	private final AdminAccountService service;

	public AdminAccountController(AdminAccountService service) {
		this.service = service;
	}

	@Operation(summary = "Listar administradores",
			description = "Contas com papel ADMIN: id, username, e-mail, habilitação, troca pendente e criação.")
	@ApiResponses({ @ApiResponse(responseCode = "200", description = "Lista de administradores"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN") })
	@GetMapping("/admins")
	public List<AdminSummary> list() {
		return service.listAdmins();
	}

	@Operation(summary = "Criar administrador",
			description = "Cria conta ADMIN habilitada com mustChangePassword=true. 409 para username/e-mail "
					+ "já usados; 400 para senha inválida.")
	@ApiResponses({ @ApiResponse(responseCode = "201", description = "Administrador criado"),
			@ApiResponse(responseCode = "400", description = "Dados/senha inválidos"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN"),
			@ApiResponse(responseCode = "409", description = "Username ou e-mail já em uso") })
	@PostMapping("/admins")
	public ResponseEntity<AdminSummary> create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody CreateAdminRequest request) {
		AdminSummary created = service.createAdmin(actor(jwt), request.username(), request.email(),
				request.password());
		return ResponseEntity.status(HttpStatus.CREATED).body(created);
	}

	@Operation(summary = "Alterar a própria senha",
			description = "Exige a senha atual, rejeita a senha default procoach e devolve um par de tokens novo. "
					+ "Refresh tokens antigos deixam de valer.")
	@ApiResponses({ @ApiResponse(responseCode = "200", description = "Senha alterada; novos tokens emitidos"),
			@ApiResponse(responseCode = "400", description = "Senha atual ausente/incorreta ou nova senha inválida"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN") })
	@PutMapping("/me/password")
	public TokenResponse changeOwnPassword(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody ChangeOwnPasswordRequest request) {
		return TokenResponse.from(service.changeOwnPassword(actor(jwt), request.currentPassword(),
				request.newPassword()));
	}

	@Operation(summary = "Resetar a senha de outro administrador",
			description = "Define uma nova senha para outro ADMIN e invalida os refresh tokens antigos dele. "
					+ "Não pode ser usada na própria conta.")
	@ApiResponses({ @ApiResponse(responseCode = "204", description = "Senha resetada"),
			@ApiResponse(responseCode = "400", description = "Nova senha inválida ou reset na própria conta"),
			@ApiResponse(responseCode = "403", description = "Sem papel ADMIN"),
			@ApiResponse(responseCode = "404", description = "Administrador inexistente") })
	@PutMapping("/admins/{userId}/password")
	public ResponseEntity<Void> resetPassword(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId,
			@Valid @RequestBody ResetAdminPasswordRequest request) {
		service.resetPassword(actor(jwt), userId, request.newPassword());
		return ResponseEntity.noContent().build();
	}

	private static UUID actor(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}
}
