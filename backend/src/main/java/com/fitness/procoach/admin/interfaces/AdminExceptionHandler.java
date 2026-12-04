package com.fitness.procoach.admin.interfaces;

import com.fitness.procoach.coach.application.CoachNotFoundException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
}
