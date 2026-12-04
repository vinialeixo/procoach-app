package com.fitness.procoach.security.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Porta de envio do convite do coach por e-mail. O token só existe em memória no
 * momento da emissão — a implementação monta o link; o hash continua sendo a
 * única coisa persistida. Mesmo padrão do {@link AthleteInviteMailer}.
 */
public interface CoachInviteMailer {

	/** Dados necessários para montar a mensagem do convite. */
	record InviteEmail(UUID coachId, String coachName, String recipient, String token, Instant expiresAt) {
	}

	/** {@code false} quando o SMTP não está configurado neste ambiente. */
	boolean available();

	/**
	 * Tenta entregar o convite. Devolve {@code false} quando o canal está
	 * desligado ou a entrega falha; o convite em si permanece válido e o link
	 * continua disponível para o admin repassar manualmente.
	 */
	boolean send(InviteEmail email);
}
