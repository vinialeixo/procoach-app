package com.fitness.procoach.security.infrastructure;

import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.fitness.procoach.security.application.PasswordResetMailer;

/**
 * Envio do link de recuperação de senha por SMTP (issue #146), reaproveitando a
 * mesma configuração {@code spring.mail.*} dos convites. Desligado por padrão;
 * sem servidor SMTP o canal fica inerte sem expor erro ao chamador.
 */
@Component
public class SmtpPasswordResetMailer implements PasswordResetMailer {

	static final String SUBJECT = "ProCoach: recuperação de senha";

	private static final Logger log = LoggerFactory.getLogger(SmtpPasswordResetMailer.class);

	private final ObjectProvider<JavaMailSender> mailSender;
	private final boolean enabled;
	private final String from;
	private final String baseUrl;

	public SmtpPasswordResetMailer(ObjectProvider<JavaMailSender> mailSender,
			@Value("${procoach.security.password-reset.email.enabled:${procoach.security.invite.email.enabled:false}}") boolean enabled,
			@Value("${procoach.security.password-reset.email.from:${procoach.security.invite.email.from:no-reply@procoach.local}}") String from,
			@Value("${procoach.security.password-reset.base-url:${procoach.security.invite.base-url:http://localhost:5173}}") String baseUrl) {
		this.mailSender = mailSender;
		this.enabled = enabled;
		this.from = from;
		this.baseUrl = baseUrl;
	}

	@Override
	public boolean available() {
		return enabled && mailSender.getIfAvailable() != null;
	}

	@Override
	public boolean send(ResetEmail email) {
		if (!available()) {
			return false;
		}
		try {
			SimpleMailMessage message = new SimpleMailMessage();
			message.setFrom(from);
			message.setTo(email.recipient());
			message.setSubject(SUBJECT);
			message.setText(bodyFor(email));
			mailSender.getObject().send(message);
			return true;
		}
		catch (RuntimeException ex) {
			log.warn("Falha ao enviar e-mail de recuperação de senha para o usuário {}", email.userId(), ex);
			return false;
		}
	}

	private String bodyFor(ResetEmail email) {
		String link = baseUrl + "/redefinir-senha?token=" + email.token();
		return """
				Olá!

				Recebemos uma solicitação para redefinir a senha da sua conta no ProCoach.
				Use o link abaixo para criar uma nova senha (válido até %s):
				%s

				Se você não solicitou esta alteração, ignore este e-mail.
				""".formatted(DateTimeFormatter.ISO_INSTANT.format(email.expiresAt()), link);
	}
}
