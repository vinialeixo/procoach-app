package com.fitness.procoach.notification.infrastructure;

import java.util.concurrent.Executor;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Infraestrutura da entrega externa: executor dedicado (fora da requisição do coach), agendamento
 * da repetição das entregas que falharam e lock distribuído (ShedLock) para múltiplas réplicas.
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
public class NotificationConfiguration {

	/**
	 * Executor da entrega. Com {@code procoach.notification.async=false} (testes) roda na própria
	 * thread, para o resultado ser determinístico.
	 */
	@Bean(name = "notificationExecutor")
	public Executor notificationExecutor(@Value("${procoach.notification.async:true}") boolean async) {
		if (!async) {
			return Runnable::run;
		}
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setThreadNamePrefix("notification-");
		executor.setCorePoolSize(2);
		executor.setMaxPoolSize(4);
		executor.setQueueCapacity(200);
		executor.initialize();
		return executor;
	}

	@Bean
	@ConditionalOnProperty(name = "procoach.notification.async", havingValue = "false")
	public AsyncConfigurer syncAsyncConfigurer() {
		return new AsyncConfigurer() {
			@Override
			public Executor getAsyncExecutor() {
				return new SyncTaskExecutor();
			}
		};
	}

	@Bean
	public LockProvider lockProvider(DataSource dataSource) {
		return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
				.withJdbcTemplate(new JdbcTemplate(dataSource))
				.usingDbTime()
				.build());
	}
}
