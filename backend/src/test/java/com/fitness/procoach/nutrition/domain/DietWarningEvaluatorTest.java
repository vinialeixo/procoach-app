package com.fitness.procoach.nutrition.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class DietWarningEvaluatorTest {

    @Test
    void evaluate_shouldDetectZeroMacrosAndSortCriticalFirst() {
        List<DietWarning> warnings = DietWarningEvaluator.evaluate(
                900, 0, 0, 100,
                null, null, null, 15.0);

        assertThat(warnings).extracting(DietWarning::code).containsExactly(
                DietWarning.WarningCode.ZERO_PROTEIN,
                DietWarning.WarningCode.ZERO_CARBOHYDRATE,
                DietWarning.WarningCode.FIBER_BELOW_RECOMMENDATION);
        assertThat(warnings.get(0).severity()).isEqualTo(DietWarning.Severity.CRITICAL);
        assertThat(warnings.get(1).severity()).isEqualTo(DietWarning.Severity.WARNING);
        assertThat(warnings.get(2).severity()).isEqualTo(DietWarning.Severity.INFO);
    }

    @Test
    void evaluate_shouldDetectCalorieMismatchTmbAggressiveDeficitAndPerKgRanges() {
        // 80 kg athlete, TMB 1800, GET 2400
        // 1500 kcal (-37.5% vs GET, < TMB), 100g P (1.25 g/kg < 1.6), 250g C, 30g F (0.375 g/kg < 0.5)
        // 4/4/9 = 400 + 1000 + 270 = 1670 (delta 170 > max(75, 50))
        List<DietWarning> warnings = DietWarningEvaluator.evaluate(
                1500, 100, 250, 30,
                80.0, 1800.0, 2400.0, null);

        assertThat(warnings).extracting(DietWarning::code).containsExactlyInAnyOrder(
                DietWarning.WarningCode.MACRO_CALORIE_MISMATCH,
                DietWarning.WarningCode.LOW_CALORIES_VS_TMB,
                DietWarning.WarningCode.AGGRESSIVE_DEFICIT,
                DietWarning.WarningCode.PROTEIN_BELOW_RANGE,
                DietWarning.WarningCode.FAT_BELOW_RANGE);
    }

    @Test
    void evaluate_shouldReturnEmptyWhenDietIsBalancedAndConsistent() {
        // 75 kg athlete, TMB 1700, GET 2400
        // 2310 kcal (-3.75% maintenance), 160g P (2.13 g/kg), 250g C, 74g F (0.98 g/kg) -> 640+1000+666 = 2306 kcal
        List<DietWarning> warnings = DietWarningEvaluator.evaluate(
                2310, 160, 250, 74,
                75.0, 1700.0, 2400.0, 30.0);

        assertThat(warnings).isEmpty();
    }
}
