package com.fitness.procoach.security.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Bloqueia a API administrativa enquanto o admin ainda não trocou a senha
 * default (T-102/US-043). A resposta é {@code 403} com
 * {@code code=PASSWORD_CHANGE_REQUIRED}, contrato já consumido pelo front, e a
 * única exceção é {@code PUT /api/v1/admin/me/password} (T-106), que precisa
 * ficar acessível justamente para concluir a troca.
 *
 * <p>O filtro roda depois do resource server, então o claim
 * {@code mustChangePassword} já vem do JWT validado — nunca do corpo ou de
 * parâmetros da requisição.</p>
 */
@Component
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

	public static final String CODE = "PASSWORD_CHANGE_REQUIRED";

	private static final String ADMIN_PATH = "/api/v1/admin";
	private static final String OWN_PASSWORD_PATH = ADMIN_PATH + "/me/password";

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		if (!(path.equals(ADMIN_PATH) || path.startsWith(ADMIN_PATH + "/"))) {
			return true;
		}
		// A troca da própria senha precisa funcionar mesmo com a flag ligada.
		return HttpMethod.PUT.matches(request.getMethod()) && path.equals(OWN_PASSWORD_PATH);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt
				&& isAdmin(authentication) && Boolean.TRUE.equals(jwt.getClaimAsBoolean("mustChangePassword"))) {
			response.setStatus(HttpStatus.FORBIDDEN.value());
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			response.setCharacterEncoding(StandardCharsets.UTF_8.name());
			response.getWriter().write("{\"code\":\"" + CODE
					+ "\",\"message\":\"Troque a senha no primeiro acesso antes de usar o painel administrativo\"}");
			return;
		}
		filterChain.doFilter(request, response);
	}

	private boolean isAdmin(Authentication authentication) {
		return authentication.getAuthorities().stream()
				.anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
	}
}
