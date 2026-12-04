package com.fitness.procoach.security.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CoachInviteTest {

	private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");

	private static CoachInvite invite() {
		return CoachInvite.create(UUID.randomUUID(), UUID.randomUUID(), "coach@exemplo.com", "hash", NOW,
				NOW.plusSeconds(3600));
	}

	@Test
	void conviteNovoEhUtilizavel() {
		assertThat(invite().isUsable(NOW)).isTrue();
	}

	@Test
	void aceiteMarcaComoUsadoENaoPodeSerReutilizado() {
		CoachInvite invite = invite();
		invite.markUsed(NOW);

		assertThat(invite.isUsable(NOW)).isFalse();
		assertThatThrownBy(() -> invite.markUsed(NOW)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void revogacaoImpedeUsoEMarcaInstante() {
		CoachInvite invite = invite();
		invite.revoke(NOW);

		assertThat(invite.isUsable(NOW)).isFalse();
		assertThat(invite.getRevokedAt()).isEqualTo(NOW);
	}

	@Test
	void conviteExpiradoNaoEhUtilizavel() {
		CoachInvite invite = invite();

		assertThat(invite.isUsable(NOW.plusSeconds(3600))).isFalse();
	}

	@Test
	void createRecusaExpiracaoNoPassado() {
		assertThatThrownBy(() -> CoachInvite.create(UUID.randomUUID(), UUID.randomUUID(), "a@b.com", "hash", NOW, NOW))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void createRecusaEmailEmBranco() {
		assertThatThrownBy(() -> CoachInvite.create(UUID.randomUUID(), UUID.randomUUID(), " ", "hash", NOW,
				NOW.plusSeconds(60))).isInstanceOf(IllegalArgumentException.class);
	}
}
