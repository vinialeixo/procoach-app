package com.fitness.procoach.assessment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class AssessmentMetricsCalculatorTest {

	private static final LocalDate ASSESSMENT_DATE = LocalDate.of(2025, 6, 15);

	private static BodyMeasurements measurements(String weightKg, String heightCm) {
		return new BodyMeasurements(new BigDecimal(weightKg), new BigDecimal(heightCm), null, null, null, null);
	}

	@Test
	void calculaImcTmbEGetDeHomem() {
		// 30 anos exatos: TMB = 10·80 + 6,25·180 − 5·30 + 5 = 1780; GET = 1780 × 1,2 = 2136.
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null);

		assertThat(metrics.imc()).isEqualByComparingTo("24.69");
		assertThat(metrics.tmbKcal()).isEqualByComparingTo("1780");
		assertThat(metrics.getKcal()).isEqualByComparingTo("2136");
	}

	@Test
	void calculaTmbEGetDeMulher() {
		// 28 anos: TMB = 10·60 + 6,25·165 − 5·28 − 161 = 1330,25 -> 1330; GET = 1596,3 -> 1596.
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("60", "165"),
				ASSESSMENT_DATE, false, LocalDate.of(1997, 6, 15), null);

		assertThat(metrics.imc()).isEqualByComparingTo("22.04");
		assertThat(metrics.tmbKcal()).isEqualByComparingTo("1330");
		assertThat(metrics.getKcal()).isEqualByComparingTo("1596");
	}

	@Test
	void idadeContaAniversarioAindaNaoOcorrido() {
		// Um dia antes do 30º aniversário o atleta ainda tem 29 anos (+5 kcal na TMB).
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 16), null);

		assertThat(metrics.tmbKcal()).isEqualByComparingTo("1785");
	}

	@Test
	void primeiraAvaliacaoNaoTemVariacaoDePeso() {
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null);

		assertThat(metrics.weightChangeKg()).isNull();
		assertThat(metrics.weightChangePercent()).isNull();
	}

	@Test
	void calculaVariacaoDePesoEmRelacaoAAnterior() {
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), new BigDecimal("82"));

		assertThat(metrics.weightChangeKg()).isEqualByComparingTo("-2.00");
		assertThat(metrics.weightChangePercent()).isEqualByComparingTo("-2.44");
	}

	@Test
	void ganhoDePesoTemSinalPositivo() {
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("84", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), new BigDecimal("80"));

		assertThat(metrics.weightChangeKg()).isEqualByComparingTo("4.00");
		assertThat(metrics.weightChangePercent()).isEqualByComparingTo("5.00");
	}

	@Test
	void dataDeAvaliacaoAntesDoNascimentoNaoQuebra() {
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				LocalDate.of(1990, 1, 1), true, LocalDate.of(1995, 6, 15), null);

		// Idade limitada a 0: TMB = 800 + 1125 + 5 = 1930.
		assertThat(metrics.tmbKcal()).isEqualByComparingTo("1930");
	}

	// ===== Testes adicionais para US-010 (cálculos automáticos) =====

	@Test
	void formulaTmbMifflinStJeorHomemValidada() {
		// Exemplo conhecido: homem, 70kg, 175cm, 30 anos
		// TMB = 10*70 + 6.25*175 - 5*30 + 5 = 700 + 1093.75 - 150 + 5 = 1648.75 -> 1649
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("70", "175"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null);

		assertThat(metrics.tmbKcal()).isEqualByComparingTo("1649");
		assertThat(metrics.getKcal()).isEqualByComparingTo("1979"); // 1649 * 1.2 = 1978.8 -> 1979
	}

	@Test
	void formulaTmbMifflinStJeorMulherValidada() {
		// Exemplo conhecido: mulher, 60kg, 165cm, 25 anos
		// TMB = 10*60 + 6.25*165 - 5*25 - 161 = 600 + 1031.25 - 125 - 161 = 1345.25 -> 1345
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("60", "165"),
				ASSESSMENT_DATE, false, LocalDate.of(2000, 6, 15), null);

		assertThat(metrics.tmbKcal()).isEqualByComparingTo("1345");
		assertThat(metrics.getKcal()).isEqualByComparingTo("1614"); // 1345 * 1.2 = 1614
	}

	@Test
	void imcCalculadoCorretamenteComCasasDecimais() {
		// peso 70kg, altura 175cm -> IMC = 70 / (1.75^2) = 22.857... -> 22.86
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("70", "175"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null);

		assertThat(metrics.imc()).isEqualByComparingTo("22.86");
	}

	@Test
	void variacaoDePesoZeroQuandoIgualAoAnterior() {
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), new BigDecimal("80"));

		assertThat(metrics.weightChangeKg()).isEqualByComparingTo("0.00");
		assertThat(metrics.weightChangePercent()).isEqualByComparingTo("0.00");
	}

	@Test
	void pesoAnteriorZeroNaoGeraVariacao() {
		// Implementação só calcula variação se previousWeightKg > 0 (signum > 0)
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), BigDecimal.ZERO);

		assertThat(metrics.weightChangeKg()).isNull();
		assertThat(metrics.weightChangePercent()).isNull();
	}

	@Test
	void alturaEmCentimetrosConvertidaParaMetrosNoImc() {
		// 180cm = 1.80m, peso 80kg -> IMC = 80 / 1.8^2 = 24.69
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null);

		assertThat(metrics.imc()).isEqualByComparingTo("24.69");
	}

	@Test
	void arredondamentoTmbEGetParaInteiro() {
		// Valores que geram casas decimais no TMB
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("65.5", "170"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null);

		// TMB e GET devem ser inteiros (arredondados)
		assertThat(metrics.tmbKcal().scale()).isLessThanOrEqualTo(0);
		assertThat(metrics.getKcal().scale()).isLessThanOrEqualTo(0);
	}

	@Test
	void pesoNegativoAnteriorNaoGeraVariacao() {
		AssessmentMetrics metrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), new BigDecimal("-5"));

		assertThat(metrics.weightChangeKg()).isNull();
		assertThat(metrics.weightChangePercent()).isNull();
	}

	// ===== Testes T-116 (#258): Harris-Benedict, Mifflin-St Jeor, Katch-McArdle e activityFactor =====

	@Test
	void formulaHarrisBenedictHomemEMulher() {
		// Homem: 80kg, 180cm, 30 anos -> 88.362 + 13.397*80 + 4.799*180 - 5.677*30 = 1853.632 -> 1854
		// GET com fator 1.55 -> 1853.632 * 1.55 = 2873.1296 -> 2873
		AssessmentMetrics maleMetrics = AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null,
				BmrEquation.HARRIS_BENEDICT, new BigDecimal("1.55"));

		assertThat(maleMetrics.tmbKcal()).isEqualByComparingTo("1854");
		assertThat(maleMetrics.getKcal()).isEqualByComparingTo("2873");

		// Mulher: 60kg, 165cm, 28 anos -> 447.593 + 9.247*60 + 3.098*165 - 4.330*28 = 1392.343 -> 1392
		// GET com fator 1.375 -> 1392.343 * 1.375 = 1914.471625 -> 1914
		AssessmentMetrics femaleMetrics = AssessmentMetricsCalculator.calculate(measurements("60", "165"),
				ASSESSMENT_DATE, false, LocalDate.of(1997, 6, 15), null,
				BmrEquation.HARRIS_BENEDICT, new BigDecimal("1.375"));

		assertThat(femaleMetrics.tmbKcal()).isEqualByComparingTo("1392");
		assertThat(femaleMetrics.getKcal()).isEqualByComparingTo("1914");
	}

	@Test
	void formulaKatchMcArdleHomemEMulherIndependeDoSexo() {
		// 80kg com 15% gordura -> LBM = 80 * 0.85 = 68kg -> TMB = 370 + 21.6 * 68 = 1838.8 -> 1839
		// GET com fator 1.4 -> 1838.8 * 1.4 = 2574.32 -> 2574
		BodyMeasurements withBf = new BodyMeasurements(new BigDecimal("80"), new BigDecimal("180"),
				new BigDecimal("15"), null, null, null);

		AssessmentMetrics maleMetrics = AssessmentMetricsCalculator.calculate(withBf,
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null,
				BmrEquation.KATCH_MCARDLE, new BigDecimal("1.4"));
		AssessmentMetrics femaleMetrics = AssessmentMetricsCalculator.calculate(withBf,
				ASSESSMENT_DATE, false, LocalDate.of(1995, 6, 15), null,
				BmrEquation.KATCH_MCARDLE, new BigDecimal("1.4"));

		assertThat(maleMetrics.tmbKcal()).isEqualByComparingTo("1839");
		assertThat(maleMetrics.getKcal()).isEqualByComparingTo("2574");
		assertThat(femaleMetrics.tmbKcal()).isEqualByComparingTo("1839");
		assertThat(femaleMetrics.getKcal()).isEqualByComparingTo("2574");
	}

	@Test
	void katchMcArdleSemBodyFatPercentageLancaErroClaro() {
		assertThatThrownBy(() -> AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null,
				BmrEquation.KATCH_MCARDLE, new BigDecimal("1.2")))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("bodyFatPercentage");
	}

	@Test
	void activityFactorMenorQueUmLancaErro() {
		assertThatThrownBy(() -> AssessmentMetricsCalculator.calculate(measurements("80", "180"),
				ASSESSMENT_DATE, true, LocalDate.of(1995, 6, 15), null,
				BmrEquation.HARRIS_BENEDICT, new BigDecimal("0.9")))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("activityFactor");
	}
}
