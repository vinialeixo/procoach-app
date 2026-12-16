package com.fitness.procoach.nutrition.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Avaliador centralizado de avisos nutricionais (T-112 / #254).
 *
 * <p>Fonte única de verdade para warnings nutricionais do ProCoach, usada tanto
 * nas mutações/leituras de {@link Diet} quanto no endpoint de pré-validação do editor.
 * Os warnings são sempre consultivos e nunca bloqueiam a decisão do coach.
 *
 * <p>Framework-agnostic: nenhuma anotação Spring/JPA.
 */
public final class DietWarningEvaluator {

    private static final double CALORIES_PER_GRAM_PROTEIN = 4.0;
    private static final double CALORIES_PER_GRAM_CARBOHYDRATE = 4.0;
    private static final double CALORIES_PER_GRAM_FAT = 9.0;
    private static final double CONSISTENCY_TOLERANCE_PERCENT = 0.05;
    private static final double CONSISTENCY_TOLERANCE_KCAL = 50.0;
    private static final double AGGRESSIVE_DEFICIT_THRESHOLD_PERCENT = -25.0;
    private static final double MIN_PROTEIN_G_PER_KG = 1.6;
    private static final double MIN_FAT_G_PER_KG = 0.5;
    private static final double MIN_FIBER_G = 25.0;

    private static final Comparator<DietWarning> BY_SEVERITY =
            Comparator.comparingInt(w -> severityRank(w.severity()));

    private DietWarningEvaluator() {
    }

    public static List<DietWarning> evaluate(Macronutrients macros,
                                             Double weightKg,
                                             Double tmbKcal,
                                             Double getKcal,
                                             Double fiberG) {
        Objects.requireNonNull(macros, "macros");
        return evaluate(macros.calories(), macros.protein(), macros.carbohydrates(), macros.fat(),
                weightKg, tmbKcal, getKcal, fiberG);
    }

    public static List<DietWarning> evaluate(double calories,
                                             double protein,
                                             double carbohydrates,
                                             double fat,
                                             Double weightKg,
                                             Double tmbKcal,
                                             Double getKcal,
                                             Double fiberG) {
        Double balancePercent = null;
        EnergyBalance.Classification classification = null;
        if (getKcal != null && getKcal > 0 && calories > 0) {
            double pct = ((calories - getKcal) / getKcal) * 100.0;
            balancePercent = pct;
            if (pct <= -5.0) {
                classification = EnergyBalance.Classification.DEFICIT;
            } else if (pct >= 5.0) {
                classification = EnergyBalance.Classification.SURPLUS;
            } else {
                classification = EnergyBalance.Classification.MAINTENANCE;
            }
        }
        return evaluateWithBalance(calories, protein, carbohydrates, fat,
                weightKg, tmbKcal, balancePercent, classification, fiberG);
    }

    public static List<DietWarning> evaluateWithBalance(double calories,
                                                        double protein,
                                                        double carbohydrates,
                                                        double fat,
                                                        Double weightKg,
                                                        Double tmbKcal,
                                                        Double balancePercent,
                                                        EnergyBalance.Classification classification,
                                                        Double fiberG) {
        List<DietWarning> result = new ArrayList<>();

        if (carbohydrates == 0) {
            result.add(DietWarning.zeroCarbohydrate());
        }
        if (fat == 0) {
            result.add(DietWarning.zeroFat());
        }
        if (protein == 0) {
            result.add(DietWarning.zeroProtein());
        }

        double calculatedCalories = protein * CALORIES_PER_GRAM_PROTEIN
                + carbohydrates * CALORIES_PER_GRAM_CARBOHYDRATE
                + fat * CALORIES_PER_GRAM_FAT;
        if (calories > 0 && calculatedCalories > 0) {
            double delta = Math.abs(calories - calculatedCalories);
            double tolerance = Math.max(calories * CONSISTENCY_TOLERANCE_PERCENT, CONSISTENCY_TOLERANCE_KCAL);
            if (delta > tolerance) {
                result.add(DietWarning.macroCalorieMismatch(calories, calculatedCalories));
            }
        }

        if (tmbKcal != null && tmbKcal > 0 && calories > 0 && calories < tmbKcal) {
            result.add(DietWarning.lowCaloriesVsTmb(calories, tmbKcal));
        }

        if (balancePercent != null
                && (classification == null || classification == EnergyBalance.Classification.DEFICIT)
                && balancePercent < AGGRESSIVE_DEFICIT_THRESHOLD_PERCENT) {
            result.add(DietWarning.aggressiveDeficit(balancePercent));
        }

        if (weightKg != null && weightKg > 0) {
            double proteinGPerKg = protein / weightKg;
            if (proteinGPerKg > 0 && proteinGPerKg < MIN_PROTEIN_G_PER_KG) {
                result.add(DietWarning.proteinBelowRange(proteinGPerKg));
            }

            double fatGPerKg = fat / weightKg;
            if (fatGPerKg > 0 && fatGPerKg < MIN_FAT_G_PER_KG) {
                result.add(DietWarning.fatBelowRange(fatGPerKg));
            }
        }

        if (fiberG != null && fiberG >= 0 && fiberG < MIN_FIBER_G) {
            result.add(DietWarning.fiberBelowRecommendation(fiberG));
        }

        result.sort(BY_SEVERITY);
        return List.copyOf(result);
    }

    private static int severityRank(DietWarning.Severity severity) {
        return switch (severity) {
            case CRITICAL -> 0;
            case WARNING -> 1;
            case INFO -> 2;
        };
    }
}
