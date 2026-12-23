package com.fitness.procoach.security.interfaces;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.fitness.procoach.athlete.application.AthleteNotFoundException;
import com.fitness.procoach.security.application.AdminAccountNotFoundException;
import com.fitness.procoach.security.application.AthleteAlreadyHasCredentialException;
import com.fitness.procoach.security.application.EmailAlreadyRegisteredException;
import com.fitness.procoach.security.application.InvalidInviteException;
import com.fitness.procoach.security.application.InvalidCredentialsException;
import com.fitness.procoach.security.application.InvalidMfaCodeException;
import com.fitness.procoach.security.application.InvalidPasswordException;
import com.fitness.procoach.security.application.InvalidPasswordResetTokenException;
import com.fitness.procoach.security.application.InvalidTokenException;
import com.fitness.procoach.security.application.MfaSetupException;
import com.fitness.procoach.security.application.SelfPasswordResetException;
import com.fitness.procoach.security.application.TooManyRequestsException;
import com.fitness.procoach.security.application.UsernameAlreadyInUseException;

/**
 * Tradução das exceções de autenticação para HTTP (T-008), no mesmo formato de
 * erro dos demais módulos ({@code message} + {@code fields} quando aplicável).
 */
@RestControllerAdvice(assignableTypes = { AuthController.class, AthleteInviteController.class,
		AthleteInviteAdminController.class, CoachInviteController.class, AdminAccountController.class })
public class SecurityExceptionHandler {

	@ExceptionHandler(InvalidCredentialsException.class)
	public ResponseEntity<Map<String, Object>> invalidCredentials(InvalidCredentialsException ex) {
		return error(HttpStatus.UNAUTHORIZED, ex.getMessage());
	}

	@ExceptionHandler(TooManyRequestsException.class)
	public ResponseEntity<Map<String, Object>> tooManyRequests(TooManyRequestsException ex) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("code", ex.getCode());
		body.put("message", ex.getMessage());
		body.put("retryAfterSeconds", ex.getRetryAfterSeconds());
		return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
				.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
				.body(body);
	}

	@ExceptionHandler(InvalidTokenException.class)
	public ResponseEntity<Map<String, Object>> invalidToken(InvalidTokenException ex) {
		return error(HttpStatus.UNAUTHORIZED, ex.getMessage());
	}

	@ExceptionHandler(InvalidMfaCodeException.class)
	public ResponseEntity<Map<String, Object>> invalidMfaCode(InvalidMfaCodeException ex) {
		return error(HttpStatus.BAD_REQUEST, ex.getMessage());
	}

	@ExceptionHandler({ InvalidInviteException.class, AthleteNotFoundException.class })
	public ResponseEntity<Map<String, Object>> inviteNotFound(RuntimeException ex) {
		return error(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	/** T-106: administrador inexistente (ou sem papel ADMIN). */
	@ExceptionHandler(AdminAccountNotFoundException.class)
	public ResponseEntity<Map<String, Object>> adminNotFound(AdminAccountNotFoundException ex) {
		return error(HttpStatus.NOT_FOUND, ex.getMessage(), AdminAccountNotFoundException.CODE);
	}

	/** T-106: reset não pode ser usado na própria conta. */
	@ExceptionHandler(SelfPasswordResetException.class)
	public ResponseEntity<Map<String, Object>> selfPasswordReset(SelfPasswordResetException ex) {
		return error(HttpStatus.BAD_REQUEST, ex.getMessage(), SelfPasswordResetException.CODE);
	}

	/** T-106: senha atual ausente/incorreta, tamanho inválido ou reuso de procoach. */
	@ExceptionHandler(InvalidPasswordException.class)
	public ResponseEntity<Map<String, Object>> invalidPassword(InvalidPasswordException ex) {
		return error(HttpStatus.BAD_REQUEST, ex.getMessage(), InvalidPasswordException.CODE);
	}

	/** Issue #146: token de recuperação de senha inválido, expirado ou já utilizado. */
	@ExceptionHandler(InvalidPasswordResetTokenException.class)
	public ResponseEntity<Map<String, Object>> invalidPasswordResetToken(InvalidPasswordResetTokenException ex) {
		return error(HttpStatus.BAD_REQUEST, ex.getMessage(), InvalidPasswordResetTokenException.CODE);
	}

	/** T-106: username duplicado na criação de admin. */
	@ExceptionHandler(UsernameAlreadyInUseException.class)
	public ResponseEntity<Map<String, Object>> usernameInUse(UsernameAlreadyInUseException ex) {
		return error(HttpStatus.CONFLICT, ex.getMessage(), UsernameAlreadyInUseException.CODE);
	}

	/** T-106: username/e-mail com formato inválido. */
	@ExceptionHandler(IllegalArgumentException.class)
	public ResponseEntity<Map<String, Object>> invalidArgument(IllegalArgumentException ex) {
		return error(HttpStatus.BAD_REQUEST, ex.getMessage(), "VALIDATION_ERROR");
	}

	@ExceptionHandler({ EmailAlreadyRegisteredException.class, MfaSetupException.class,
			AthleteAlreadyHasCredentialException.class })
	public ResponseEntity<Map<String, Object>> conflict(RuntimeException ex) {
		String code = null;
		if (ex instanceof EmailAlreadyRegisteredException) {
			code = EmailAlreadyRegisteredException.CODE;
		}
		else if (ex instanceof AthleteAlreadyHasCredentialException) {
			code = AthleteAlreadyHasCredentialException.CODE;
		}
		return error(HttpStatus.CONFLICT, ex.getMessage(), code);
	}

	/** T-077: revogação de convite não pendente (aceito/revogado/expirado). */
	@ExceptionHandler(IllegalStateException.class)
	public ResponseEntity<Map<String, Object>> illegalState(IllegalStateException ex) {
		return error(HttpStatus.CONFLICT, ex.getMessage());
	}

	/**
	 * Duas requisições gravaram a mesma conta ao mesmo tempo e o retry automático do
	 * serviço se esgotou (guard de versionamento do JPA). A conta permanece íntegra;
	 * 409 orienta o cliente a repetir a operação.
	 */
	@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
	public ResponseEntity<Map<String, Object>> optimisticLock(ObjectOptimisticLockingFailureException ex) {
		return error(HttpStatus.CONFLICT, "A conta foi atualizada por outra requisição simultânea; tente novamente");
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Map<String, Object>> validation(MethodArgumentNotValidException ex) {
		Map<String, String> fields = ex.getBindingResult().getFieldErrors().stream()
				.collect(Collectors.toMap(FieldError::getField, FieldError::getDefaultMessage, (a, b) -> a,
						LinkedHashMap::new));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("message", "Campos inválidos ou ausentes");
		body.put("fields", fields);
		return ResponseEntity.badRequest().body(body);
	}

	private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
		return error(status, message, null);
	}

	private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message, String code) {
		Map<String, Object> body = new LinkedHashMap<>();
		if (code != null) {
			body.put("code", code);
		}
		body.put("message", message);
		return ResponseEntity.status(status).body(body);
	}
}
