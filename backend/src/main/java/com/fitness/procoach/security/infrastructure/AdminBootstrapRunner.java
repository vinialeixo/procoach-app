package com.fitness.procoach.security.infrastructure;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.fitness.procoach.security.application.AdminBootstrapService;

/**
 * Executa o bootstrap do admin default no startup (T-102/US-043). As
 * credenciais podem ser sobrescritas por ambiente em produção; os defaults
 * {@code admin}/{@code procoach} existem apenas para o primeiro acesso.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

	private final AdminBootstrapService bootstrapService;
	private final String username;
	private final String email;
	private final String password;

	public AdminBootstrapRunner(AdminBootstrapService bootstrapService,
			@Value("${procoach.security.bootstrap-admin.username:admin}") String username,
			@Value("${procoach.security.bootstrap-admin.email:admin@procoach.local}") String email,
			@Value("${procoach.security.bootstrap-admin.password:procoach}") String password) {
		this.bootstrapService = bootstrapService;
		this.username = username;
		this.email = email;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		bootstrapService.ensureDefaultAdmin(username, email, password);
	}
}
