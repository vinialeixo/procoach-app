import {
  computeDietWarnings,
  sortDietWarnings,
  type DietObjective,
  type DietWarning,
  type EnergyBalance,
  type Macronutrients,
} from "./diets";

/**
 * #315 — Simulação Consultiva (What-If).
 *
 * Laboratório 100% efêmero: nada aqui persiste, audita ou chama o backend.
 * A prévia é calculada no cliente a partir do `EnergyBalance` oficial (TMB,
 * NEAT, TEF e gasto de treino já calculados pelo núcleo) somando apenas o
 * delta hipotético de cardio (METs líquidos) e as metas nutricionais
 * simuladas. Os avisos reutilizam `computeDietWarnings` (mesma regra do
 * editor). Quando o endpoint `POST /athletes/{id}/energy-simulation` existir,
 * apenas `simulateEnergy` é trocado — o contrato abaixo foi desenhado para
 * espelhar o DTO descrito na issue.
 */

/** Conversão teórica usada na estimativa de variação de peso (kcal por kg). */
export const KCAL_PER_KG = 7700;

export type CardioInput = {
  sessionsPerWeek: number;
  minutesPerSession: number;
  met: number;
};

export type NutritionStrategy =
  | { mode: "balance"; balancePercent: number }
  | { mode: "calories"; targetCalories: number };

export type SimulationScenario = {
  /** Peso usado nos cálculos (kg). */
  weightKg: number;
  cardio: CardioInput;
  nutrition: NutritionStrategy;
  proteinGPerKg: number;
  fatGPerKg: number;
};

export type SimulationBaseline = Pick<
  EnergyBalance,
  "tmbKcal" | "neatKcal" | "tefKcal" | "trainingKcal" | "getKcal" | "weightKg"
>;

export type SimulatedMacros = Macronutrients & {
  proteinPerKg: number;
  carbsPerKg: number;
  fatPerKg: number;
  proteinPct: number;
  carbsPct: number;
  fatPct: number;
};

export type SimulationResult = {
  tmbKcal: number;
  neatKcal: number;
  tefKcal: number;
  currentTrainingKcal: number;
  simulatedTrainingDeltaKcal: number;
  simulatedTrainingKcal: number;
  baselineGetKcal: number;
  simulatedGetKcal: number;
  macros: SimulatedMacros;
  balanceKcal: number;
  balancePercent: number;
  estimatedWeeklyDeltaKg: number;
  objective: DietObjective;
  /** true quando proteína + gordura já excedem as calorias-alvo. */
  carbohydrateClamped: boolean;
  warnings: DietWarning[];
};

export type CurrentDietComparison = {
  calories: number;
  protein: number;
  carbohydrates: number;
  fat: number;
};

export type SimulationDelta = {
  calories: number;
  protein: number;
  carbohydrates: number;
  fat: number;
  /** Variação de balanço (kcal/dia) frente ao balanço atual da dieta. */
  balanceKcal: number | null;
};

export type WhatIfPrefill = {
  objective: DietObjective;
  calories: number;
  protein: number;
  carbohydrates: number;
  fat: number;
  changeReason: string;
};

export type WhatIfPreset = {
  id: string;
  label: string;
  hint: string;
  build: (ctx: PresetContext) => SimulationScenario;
};

export type PresetContext = {
  weightKg: number;
  currentCalories: number | null;
  proteinGPerKg: number;
  fatGPerKg: number;
};

const NO_CARDIO: CardioInput = { sessionsPerWeek: 0, minutesPerSession: 30, met: 6 };

function finitePositive(value: number, fallback = 0): number {
  return Number.isFinite(value) && value > 0 ? value : fallback;
}

/** Gasto líquido semanal de cardio (kcal): (MET − 1) × kg × horas. */
export function weeklyCardioKcal(cardio: CardioInput, weightKg: number): number {
  const sessions = finitePositive(cardio.sessionsPerWeek);
  const minutes = finitePositive(cardio.minutesPerSession);
  const met = finitePositive(cardio.met);
  if (sessions === 0 || minutes === 0 || met <= 1) return 0;
  return (met - 1) * weightKg * (minutes / 60) * sessions;
}

export function objectiveForBalance(balancePercent: number): DietObjective {
  if (balancePercent <= -3) return "CUTTING";
  if (balancePercent >= 3) return "HYPERTROPHY";
  return "MAINTENANCE";
}

export function simulateEnergy(
  baseline: SimulationBaseline,
  scenario: SimulationScenario
): SimulationResult {
  const weightKg = finitePositive(scenario.weightKg, baseline.weightKg);
  const currentTrainingKcal = baseline.trainingKcal ?? 0;
  const tefKcal = baseline.tefKcal ?? 0;
  // NEAT ausente no contrato: usa o resíduo do GET integrado para não perder gasto.
  const neatKcal =
    baseline.neatKcal ??
    Math.max(0, baseline.getKcal - baseline.tmbKcal - tefKcal - currentTrainingKcal);
  const simulatedTrainingDeltaKcal = weeklyCardioKcal(scenario.cardio, weightKg) / 7;
  const simulatedTrainingKcal = currentTrainingKcal + simulatedTrainingDeltaKcal;

  const simulatedGetKcal =
    baseline.tmbKcal + neatKcal + tefKcal + simulatedTrainingKcal;

  const rawTarget =
    scenario.nutrition.mode === "calories"
      ? scenario.nutrition.targetCalories
      : simulatedGetKcal * (1 + scenario.nutrition.balancePercent / 100);
  const calories = Math.max(0, Math.round(rawTarget));

  const protein = Math.round(finitePositive(scenario.proteinGPerKg) * weightKg);
  const fat = Math.round(finitePositive(scenario.fatGPerKg) * weightKg);
  const remaining = calories - protein * 4 - fat * 9;
  const carbohydrateClamped = remaining < 0;
  const carbohydrates = Math.max(0, Math.round(remaining / 4));

  const balanceKcal = calories - simulatedGetKcal;
  const balancePercent = simulatedGetKcal > 0 ? (balanceKcal / simulatedGetKcal) * 100 : 0;
  const pct = (kcal: number) => (calories > 0 ? (kcal / calories) * 100 : 0);

  const macros: SimulatedMacros = {
    calories,
    protein,
    carbohydrates,
    fat,
    proteinPerKg: weightKg > 0 ? protein / weightKg : 0,
    carbsPerKg: weightKg > 0 ? carbohydrates / weightKg : 0,
    fatPerKg: weightKg > 0 ? fat / weightKg : 0,
    proteinPct: pct(protein * 4),
    carbsPct: pct(carbohydrates * 4),
    fatPct: pct(fat * 9),
  };

  const warnings = sortDietWarnings(
    computeDietWarnings(
      { calories, protein, carbohydrates, fat },
      {
        weightKg,
        tmbKcal: baseline.tmbKcal,
        getKcal: simulatedGetKcal,
      }
    )
  );

  return {
    tmbKcal: baseline.tmbKcal,
    neatKcal,
    tefKcal,
    currentTrainingKcal,
    simulatedTrainingDeltaKcal,
    simulatedTrainingKcal,
    baselineGetKcal: baseline.getKcal,
    simulatedGetKcal,
    macros,
    balanceKcal,
    balancePercent,
    estimatedWeeklyDeltaKg: (balanceKcal * 7) / KCAL_PER_KG,
    objective: objectiveForBalance(balancePercent),
    carbohydrateClamped,
    warnings,
  };
}

export function compareWithCurrentDiet(
  result: SimulationResult,
  current: CurrentDietComparison | null,
  currentBalanceKcal: number | null
): SimulationDelta | null {
  if (!current) return null;
  return {
    calories: result.macros.calories - current.calories,
    protein: result.macros.protein - current.protein,
    carbohydrates: result.macros.carbohydrates - current.carbohydrates,
    fat: result.macros.fat - current.fat,
    balanceKcal:
      currentBalanceKcal === null ? null : result.balanceKcal - currentBalanceKcal,
  };
}

const fmt = (value: number, digits = 0) =>
  value.toLocaleString("pt-BR", { maximumFractionDigits: digits });

function signed(value: number, suffix: string, digits = 0): string {
  const rounded = Number(value.toFixed(digits));
  return `${rounded > 0 ? "+" : ""}${fmt(rounded, digits)}${suffix}`;
}

/** Texto sugerido (editável) para o motivo de auditoria da nova versão. */
export function draftChangeReason(
  result: SimulationResult,
  scenario: SimulationScenario,
  current: CurrentDietComparison | null
): string {
  const parts: string[] = [];
  if (current) {
    parts.push(
      `Ajuste simulado (What-If): ${fmt(current.calories)} → ${fmt(result.macros.calories)} kcal`
    );
  } else {
    parts.push(`Meta simulada (What-If): ${fmt(result.macros.calories)} kcal`);
  }
  parts.push(
    `P ${fmt(result.macros.protein)} g · C ${fmt(result.macros.carbohydrates)} g · G ${fmt(result.macros.fat)} g`
  );
  const weeklyCardio = weeklyCardioKcal(scenario.cardio, scenario.weightKg);
  if (weeklyCardio > 0) {
    parts.push(
      `cardio simulado ${fmt(scenario.cardio.sessionsPerWeek)}×${fmt(scenario.cardio.minutesPerSession)} min @ MET ${fmt(scenario.cardio.met, 1)}`
    );
  }
  parts.push(
    `balanço ${signed(result.balanceKcal, " kcal/dia")} vs GET simulado de ${fmt(result.simulatedGetKcal)} kcal`
  );
  return `${parts.join("; ")}.`;
}

export function buildPrefill(
  result: SimulationResult,
  scenario: SimulationScenario,
  current: CurrentDietComparison | null
): WhatIfPrefill {
  return {
    objective: result.objective,
    calories: result.macros.calories,
    protein: result.macros.protein,
    carbohydrates: result.macros.carbohydrates,
    fat: result.macros.fat,
    changeReason: draftChangeReason(result, scenario, current),
  };
}

export const WHAT_IF_PRESETS: WhatIfPreset[] = [
  {
    id: "keep-food-add-cardio",
    label: "Manter comida + subir cardio",
    hint: "Calorias atuais, 3 × 30 min @ MET 6",
    build: ({ weightKg, currentCalories, proteinGPerKg, fatGPerKg }) => ({
      weightKg,
      cardio: { sessionsPerWeek: 3, minutesPerSession: 30, met: 6 },
      nutrition:
        currentCalories !== null
          ? { mode: "calories", targetCalories: currentCalories }
          : { mode: "balance", balancePercent: -10 },
      proteinGPerKg,
      fatGPerKg,
    }),
  },
  {
    id: "recomp-deficit",
    label: "Recompor déficit −20% GET",
    hint: "Sem cardio extra, P 2,0 · G 0,8 g/kg",
    build: ({ weightKg }) => ({
      weightKg,
      cardio: NO_CARDIO,
      nutrition: { mode: "balance", balancePercent: -20 },
      proteinGPerKg: 2,
      fatGPerKg: 0.8,
    }),
  },
  {
    id: "refeed",
    label: "Refeed / Manutenção",
    hint: "Balanço zero com o GET simulado",
    build: ({ weightKg, proteinGPerKg, fatGPerKg }) => ({
      weightKg,
      cardio: NO_CARDIO,
      nutrition: { mode: "balance", balancePercent: 0 },
      proteinGPerKg,
      fatGPerKg,
    }),
  },
  {
    id: "controlled-surplus",
    label: "Superávit controlado +10%",
    hint: "Ganho gradual, P 2,0 · G 0,9 g/kg",
    build: ({ weightKg }) => ({
      weightKg,
      cardio: NO_CARDIO,
      nutrition: { mode: "balance", balancePercent: 10 },
      proteinGPerKg: 2,
      fatGPerKg: 0.9,
    }),
  },
];

/** Cenário inicial = dieta atual intacta (nenhum delta): ponto de partida honesto. */
export function initialScenario(ctx: PresetContext): SimulationScenario {
  return {
    weightKg: ctx.weightKg,
    cardio: NO_CARDIO,
    nutrition:
      ctx.currentCalories !== null
        ? { mode: "calories", targetCalories: ctx.currentCalories }
        : { mode: "balance", balancePercent: 0 },
    proteinGPerKg: ctx.proteinGPerKg,
    fatGPerKg: ctx.fatGPerKg,
  };
}
