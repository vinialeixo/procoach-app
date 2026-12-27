import { describe, expect, it } from "vitest";
import {
  KCAL_PER_KG,
  WHAT_IF_PRESETS,
  buildPrefill,
  compareWithCurrentDiet,
  initialScenario,
  objectiveForBalance,
  simulateEnergy,
  weeklyCardioKcal,
  type SimulationBaseline,
  type SimulationScenario,
} from "./energy-simulation";

const baseline: SimulationBaseline = {
  weightKg: 80,
  tmbKcal: 1800,
  neatKcal: 700,
  tefKcal: 250,
  trainingKcal: 250,
  getKcal: 3000,
};

const maintain: SimulationScenario = {
  weightKg: 80,
  cardio: { sessionsPerWeek: 0, minutesPerSession: 30, met: 6 },
  nutrition: { mode: "balance", balancePercent: 0 },
  proteinGPerKg: 2,
  fatGPerKg: 0.8,
};

describe("energy-simulation (#315 What-If)", () => {
  it("sem cardio extra mantém o GET e fecha o balanço em zero na manutenção", () => {
    const result = simulateEnergy(baseline, maintain);
    expect(result.simulatedTrainingDeltaKcal).toBe(0);
    expect(result.simulatedGetKcal).toBe(3000);
    expect(result.macros.calories).toBe(3000);
    expect(result.balanceKcal).toBeCloseTo(0);
    expect(result.estimatedWeeklyDeltaKg).toBeCloseTo(0);
    expect(result.objective).toBe("MAINTENANCE");
  });

  it("usa METs líquidos: 4 × 30 min @ MET 7 com 80 kg soma 960 kcal/sem", () => {
    const cardio = { sessionsPerWeek: 4, minutesPerSession: 30, met: 7 };
    expect(weeklyCardioKcal(cardio, 80)).toBeCloseTo(960);
    const result = simulateEnergy(baseline, { ...maintain, cardio });
    expect(result.simulatedTrainingDeltaKcal).toBeCloseTo(960 / 7);
    expect(result.simulatedGetKcal).toBeCloseTo(3000 + 960 / 7);
  });

  it("cardio extra com calorias fixas alarga o déficit e projeta perda semanal", () => {
    const withoutCardio = simulateEnergy(baseline, {
      ...maintain,
      nutrition: { mode: "calories", targetCalories: 2700 },
    });
    const withCardio = simulateEnergy(baseline, {
      ...maintain,
      cardio: { sessionsPerWeek: 4, minutesPerSession: 30, met: 7 },
      nutrition: { mode: "calories", targetCalories: 2700 },
    });
    expect(withCardio.balanceKcal).toBeLessThan(withoutCardio.balanceKcal);
    expect(withCardio.estimatedWeeklyDeltaKg).toBeCloseTo(
      (withCardio.balanceKcal * 7) / KCAL_PER_KG
    );
    expect(withCardio.estimatedWeeklyDeltaKg).toBeLessThan(0);
  });

  it("deriva macros por g/kg e carboidrato pelo restante 4/4/9", () => {
    const result = simulateEnergy(baseline, {
      ...maintain,
      nutrition: { mode: "balance", balancePercent: -20 },
    });
    expect(result.macros.calories).toBe(2400);
    expect(result.macros.protein).toBe(160);
    expect(result.macros.fat).toBe(64);
    expect(result.macros.carbohydrates).toBe(296);
    expect(result.objective).toBe("CUTTING");
    expect(result.carbohydrateClamped).toBe(false);
  });

  it("trava carboidrato em 0 e sinaliza avisos quando P + G excedem as calorias", () => {
    const result = simulateEnergy(baseline, {
      ...maintain,
      nutrition: { mode: "calories", targetCalories: 1200 },
      proteinGPerKg: 3,
      fatGPerKg: 1.5,
    });
    expect(result.macros.carbohydrates).toBe(0);
    expect(result.carbohydrateClamped).toBe(true);
    const codes = result.warnings.map((w) => w.code);
    expect(codes).toContain("ZERO_CARBOHYDRATE");
    expect(codes).toContain("MACRO_CALORIE_MISMATCH");
  });

  it("classifica objetivo pelo balanço percentual", () => {
    expect(objectiveForBalance(-10)).toBe("CUTTING");
    expect(objectiveForBalance(2)).toBe("MAINTENANCE");
    expect(objectiveForBalance(10)).toBe("HYPERTROPHY");
  });

  it("compara com a dieta atual e devolve null quando não há dieta", () => {
    const result = simulateEnergy(baseline, {
      ...maintain,
      nutrition: { mode: "balance", balancePercent: -20 },
    });
    expect(compareWithCurrentDiet(result, null, null)).toBeNull();
    const delta = compareWithCurrentDiet(
      result,
      { calories: 2800, protein: 150, carbohydrates: 350, fat: 70 },
      -200
    );
    expect(delta?.calories).toBe(-400);
    expect(delta?.protein).toBe(10);
    expect(delta?.balanceKcal).toBeCloseTo(result.balanceKcal + 200);
    expect(compareWithCurrentDiet(result, { calories: 2800, protein: 1, carbohydrates: 1, fat: 1 }, null)?.balanceKcal).toBeNull();
  });

  it("preset 'Manter comida + subir cardio' preserva as calorias atuais", () => {
    const preset = WHAT_IF_PRESETS.find((p) => p.id === "keep-food-add-cardio")!;
    const scenario = preset.build({
      weightKg: 80,
      currentCalories: 2600,
      proteinGPerKg: 2,
      fatGPerKg: 0.8,
    });
    const result = simulateEnergy(baseline, scenario);
    expect(result.macros.calories).toBe(2600);
    expect(result.simulatedTrainingDeltaKcal).toBeGreaterThan(0);
  });

  it("monta o pré-preenchimento com motivo de auditoria editável", () => {
    const scenario = initialScenario({
      weightKg: 80,
      currentCalories: 2800,
      proteinGPerKg: 2,
      fatGPerKg: 0.8,
    });
    const result = simulateEnergy(baseline, {
      ...scenario,
      nutrition: { mode: "balance", balancePercent: -20 },
    });
    const prefill = buildPrefill(result, scenario, {
      calories: 2800,
      protein: 160,
      carbohydrates: 340,
      fat: 64,
    });
    expect(prefill.objective).toBe("CUTTING");
    expect(prefill.calories).toBe(2400);
    expect(prefill.changeReason).toContain("2.800 → 2.400 kcal");
    expect(prefill.changeReason).toContain("What-If");
  });
});
