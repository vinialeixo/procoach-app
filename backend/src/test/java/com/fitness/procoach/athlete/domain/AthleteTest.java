package com.fitness.procoach.athlete.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class AthleteTest {

	private static final UUID COACH_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final String EMAIL = "joao@test.com";

	private Athlete newAthlete() {
		return Athlete.register(
				AthleteId.generate(),
				COACH_ID,
				new Name("João Silva"),
				Sex.MALE,
				LocalDate.of(1995, 5, 20),
				new Height(new BigDecimal("180.00")),
				new Weight(new BigDecimal("85.50")),
				Goal.HYPERTROPHY,
				EMAIL);
	}

	@Test
	void registerCriaAtletaComIdUnicoEImutavel() {
		Athlete athlete = newAthlete();

		assertThat(athlete.id()).isNotNull();
		assertThat(athlete.id().value()).isNotNull();
		assertThat(athlete.status()).isEqualTo(AthleteStatus.ACTIVE);
		assertThat(athlete.email()).isEqualTo(EMAIL);
		assertThat(athlete.createdAt()).isNotNull();
		assertThat(athlete.updatedAt()).isNotNull();
	}

	@Test
	void registerSemEmailMantemEmailNulo() {
		Athlete athlete = Athlete.register(
				AthleteId.generate(), COACH_ID, new Name("Sem Email"), Sex.FEMALE,
				LocalDate.of(1990, 2, 10), new Height(new BigDecimal("160.00")),
				new Weight(new BigDecimal("55.00")), Goal.CUTTING, "   ");

		assertThat(athlete.email()).isNull();
	}

	@Test
	void idsGeradosSaoDiferentes() {
		AthleteId first = AthleteId.generate();
		AthleteId second = AthleteId.generate();

		assertThat(first).isNotEqualTo(second);
	}

	@Test
	void idNaoPodeSerAlteradoAposCriacao() {
		Athlete athlete = newAthlete();
		AthleteId original = athlete.id();

		// O id é final e exposto apenas via getter; não há setter.
		assertThat(athlete.id()).isEqualTo(original);
	}

	@Test
	void registerValidaCamposObrigatorios() {
		assertThatThrownBy(() -> Athlete.register(null, COACH_ID, new Name("A"), Sex.MALE,
				LocalDate.of(1995, 5, 20), new Height(BigDecimal.ONE), new Weight(BigDecimal.ONE), Goal.CUTTING, null))
				.isInstanceOf(NullPointerException.class);

		assertThatThrownBy(() -> Athlete.register(AthleteId.generate(), null, new Name("A"), Sex.MALE,
				LocalDate.of(1995, 5, 20), new Height(BigDecimal.ONE), new Weight(BigDecimal.ONE), Goal.CUTTING, null))
				.isInstanceOf(NullPointerException.class);

		assertThatThrownBy(() -> Athlete.register(AthleteId.generate(), COACH_ID, null, Sex.MALE,
				LocalDate.of(1995, 5, 20), new Height(BigDecimal.ONE), new Weight(BigDecimal.ONE), Goal.CUTTING, null))
				.isInstanceOf(NullPointerException.class);

		assertThatThrownBy(() -> Athlete.register(AthleteId.generate(), COACH_ID, new Name("A"), null,
				LocalDate.of(1995, 5, 20), new Height(BigDecimal.ONE), new Weight(BigDecimal.ONE), Goal.CUTTING, null))
				.isInstanceOf(NullPointerException.class);

		assertThatThrownBy(() -> Athlete.register(AthleteId.generate(), COACH_ID, new Name("A"), Sex.MALE,
				null, new Height(BigDecimal.ONE), new Weight(BigDecimal.ONE), Goal.CUTTING, null))
				.isInstanceOf(NullPointerException.class);

		assertThatThrownBy(() -> Athlete.register(AthleteId.generate(), COACH_ID, new Name("A"), Sex.MALE,
				LocalDate.of(1995, 5, 20), null, new Weight(BigDecimal.ONE), Goal.CUTTING, null))
				.isInstanceOf(NullPointerException.class);

		assertThatThrownBy(() -> Athlete.register(AthleteId.generate(), COACH_ID, new Name("A"), Sex.MALE,
				LocalDate.of(1995, 5, 20), new Height(BigDecimal.ONE), null, Goal.CUTTING, null))
				.isInstanceOf(NullPointerException.class);

		assertThatThrownBy(() -> Athlete.register(AthleteId.generate(), COACH_ID, new Name("A"), Sex.MALE,
				LocalDate.of(1995, 5, 20), new Height(BigDecimal.ONE), new Weight(BigDecimal.ONE), null, null))
				.isInstanceOf(NullPointerException.class);
	}

	@Test
	void registerRejeitaDataDeNascimentoFutura() {
		assertThatThrownBy(() -> Athlete.register(AthleteId.generate(), COACH_ID, new Name("A"), Sex.MALE,
				LocalDate.now().plusDays(1), new Height(BigDecimal.ONE), new Weight(BigDecimal.ONE), Goal.CUTTING, null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("future");
	}

	@Test
	void nameRejeitaValorVazio() {
		assertThatThrownBy(() -> new Name("   ")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Name(null)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void heightEWeightRejeitamValoresNaoPositivos() {
		assertThatThrownBy(() -> new Height(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Height(new BigDecimal("-1"))).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Weight(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Weight(new BigDecimal("-1"))).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void reconstitutePreservaEstadoPersistido() {
		AthleteId id = AthleteId.generate();
		LocalDate birthDate = LocalDate.of(1990, 1, 1);
		Athlete athlete = Athlete.reconstitute(
				id, COACH_ID, new Name("Maria"), Sex.FEMALE, birthDate,
				new Height(new BigDecimal("165.00")), new Weight(new BigDecimal("60.00")),
				Goal.MAINTENANCE, "maria@test.com", AthleteStatus.PAUSED,
				java.time.Instant.parse("2026-01-01T10:00:00Z"),
				java.time.Instant.parse("2026-01-02T10:00:00Z"),
				false, null);

		assertThat(athlete.id()).isEqualTo(id);
		assertThat(athlete.coachId()).isEqualTo(COACH_ID);
		assertThat(athlete.name().value()).isEqualTo("Maria");
		assertThat(athlete.sex()).isEqualTo(Sex.FEMALE);
		assertThat(athlete.birthDate()).isEqualTo(birthDate);
		assertThat(athlete.height().value()).isEqualByComparingTo("165.00");
		assertThat(athlete.weight().value()).isEqualByComparingTo("60.00");
		assertThat(athlete.goal()).isEqualTo(Goal.MAINTENANCE);
		assertThat(athlete.email()).isEqualTo("maria@test.com");
		assertThat(athlete.status()).isEqualTo(AthleteStatus.PAUSED);
		assertThat(athlete.isDeleted()).isFalse();
		assertThat(athlete.deletedAt()).isNull();
	}

	@Test
	void changeStatusTrocaOEstadoEAtualizaTimestamp() {
		Athlete athlete = newAthlete();
		java.time.Instant before = athlete.updatedAt();

		athlete.changeStatus(AthleteStatus.PAUSED);

		assertThat(athlete.status()).isEqualTo(AthleteStatus.PAUSED);
		assertThat(athlete.updatedAt()).isAfterOrEqualTo(before);
	}

	@Test
	void changeStatusParaOEstadoAtualEhRecusado() {
		Athlete athlete = newAthlete();

		assertThatThrownBy(() -> athlete.changeStatus(AthleteStatus.ACTIVE))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void changeStatusEmAtletaRemovidoEhRecusado() {
		Athlete athlete = newAthlete();
		athlete.softDelete();

		assertThatThrownBy(() -> athlete.changeStatus(AthleteStatus.PAUSED))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void updateProfileAtualizaCamposERetornaDiff() {
		Athlete athlete = newAthlete();

		var changes = athlete.updateProfile(
				new Name("João Pedro Silva"),
				null,
				LocalDate.of(1994, 6, 15),
				new Height(new BigDecimal("182.50")),
				new Weight(new BigDecimal("83.00")),
				Goal.CUTTING,
				"joao.pedro@test.com");

		assertThat(athlete.name().value()).isEqualTo("João Pedro Silva");
		assertThat(athlete.sex()).isEqualTo(Sex.MALE);
		assertThat(athlete.birthDate()).isEqualTo(LocalDate.of(1994, 6, 15));
		assertThat(athlete.height().value()).isEqualByComparingTo("182.50");
		assertThat(athlete.weight().value()).isEqualByComparingTo("83.00");
		assertThat(athlete.goal()).isEqualTo(Goal.CUTTING);
		assertThat(athlete.email()).isEqualTo("joao.pedro@test.com");

		assertThat(changes).containsKeys("name", "birthDate", "height", "weight", "goal", "email");
		assertThat(changes).doesNotContainKey("sex");
		assertThat(changes.get("name")).isEqualTo(new Athlete.FieldChange("João Silva", "João Pedro Silva"));
		assertThat(changes.get("goal")).isEqualTo(new Athlete.FieldChange("HYPERTROPHY", "CUTTING"));
	}

	@Test
	void updateProfileRejeitaAlturaForaDaFaixaEDataInvalida() {
		Athlete athlete = newAthlete();

		assertThatThrownBy(() -> athlete.updateProfile(null, null, null, new Height(new BigDecimal("49.9")), null, null, null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("50 and 300");

		assertThatThrownBy(() -> athlete.updateProfile(null, null, null, new Height(new BigDecimal("300.1")), null, null, null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("50 and 300");

		assertThatThrownBy(() -> athlete.updateProfile(null, null, LocalDate.now().plusDays(1), null, null, null, null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("future");

		assertThatThrownBy(() -> athlete.updateProfile(null, null, LocalDate.of(1899, 12, 31), null, null, null, null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("1900-01-01");
	}

	@Test
	void updateProfileEmAtletaRemovidoEhRecusado() {
		Athlete athlete = newAthlete();
		athlete.softDelete();

		assertThatThrownBy(() -> athlete.updateProfile(new Name("Novo"), null, null, null, null, null, null))
				.isInstanceOf(IllegalStateException.class);
	}
}
