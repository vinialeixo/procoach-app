package com.fitness.procoach.admin.interfaces;

import com.fitness.procoach.admin.application.CoachHasActiveAthletesException;
import com.fitness.procoach.admin.application.CoachInviteNotPendingException;
import com.fitness.procoach.admin.application.InvalidCoachStatusTransitionException;
import com.fitness.procoach.coach.application.CoachNotFoundException;
import com.fitness.procoach.security.application.EmailAlreadyRegisteredException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Erros da API administrativa de coaches (T-104/US-043). */
@RestControllerAdvice(assignableTypes = AdminCoachController.class)
public class AdminExceptionHandler {

	/** Coach inexistente ou arquivado (não visível no painel). */
	@ExceptionHandler(CoachNotFoundException.class)
	public ResponseEntity<Map<String, Object>> handleNotFound(CoachNotFoundException ex) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("timestamp", Instant.now());
		body.put("status", 404);
		body.put("code", CoachNotFoundException.CODE);
		body.put("error", ex.getMessage());
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
	}

	/** Filtro/status inválido na query string. */
	@ExceptionHandler({ IllegalArgumentException.class, MethodArgumentTypeMismatchException.class })
	public ResponseEntity<Map<String, Object>> handleBadRequest(Exception ex) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("timestamp", Instant.now());
		body.put("status", 400);
		body.put("code", "VALIDATION_ERROR");
		body.put("error", ex.getMessage());
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
	}

	/** Corpo inválido (nome/e-mail/status/motivo) — T-105. */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
		Map<String, String> fields = ex.getBindingResult().getFieldErrors().stream()
				.collect(Collectors.toMap(FieldError::getField, FieldError::getDefaultMessage, (a, b) -> a,
						LinkedHashMap::new));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("timestamp", Instant.now());
		body.put("status", 400);
		body.put("code", "VALIDATION_ERROR");
		body.put("error", "Campos inválidos ou ausentes");
		body.put("fields", fields);
		return ResponseEntity.badRequest().body(body);
	}

	/** E-mail já cadastrado na criação do coach (T-105). */
	@ExceptionHandler(EmailAlreadyRegisteredException.class)
	public ResponseEntity<Map<String, Object>> handleEmailAlreadyRegistered(EmailAlreadyRegisteredException ex) {
		return conflict("EMAIL_ALREADY_REGISTERED", ex.getMessage());
	}

	/** Arquivar coach com atletas ativos: 409 + contagem (T-105/US-043). */
	@ExceptionHandler(CoachHasActiveAthletesException.class)
	public ResponseEntity<Map<String, Object>> handleActiveAthletes(CoachHasActiveAthletesException ex) {
		Map<String, Object> body = conflictBody(CoachHasActiveAthletesException.CODE, ex.getMessage());
		body.put("activeAthletes", ex.activeAthletes());
		return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
	}

	/** Transição de status inválida (T-105/US-043). */
	@ExceptionHandler(InvalidCoachStatusTransitionException.class)
	public ResponseEntity<Map<String, Object>> handleInvalidTransition(InvalidCoachStatusTransitionException ex) {
		return conflict(InvalidCoachStatusTransitionException.CODE, ex.getMessage());
	}

	/** Reenvio/revogação sem convite pendente (T-105/US-043). */
	@ExceptionHandler(CoachInviteNotPendingException.class)
	public ResponseEntity<Map<String, Object>> handleInviteNotPending(CoachInviteNotPendingException ex) {
		return conflict(CoachInviteNotPendingException.CODE, ex.getMessage());
	}

	private static ResponseEntity<Map<String, Object>> conflict(String code, String message) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(conflictBody(code, message));
	}

	private static Map<String, Object> conflictBody(String code, String message) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("timestamp", Instant.now());
		body.put("status", 409);
		body.put("code", code);
		body.put("error", message);
		return body;
	}
}
