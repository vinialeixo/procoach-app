import { describe, expect, it } from "vitest";
import type { Assessment } from "./assessments";
import type { DietVersion, EnergyBalance, Meal, MealItem } from "./diets";
import type { Periodization, TrainingPlan, TrainingSession } from "./training";
import {
  formatAssessmentComparisonSummary,
  formatDietSummary,
  formatInviteNote,
  formatTrainingSummary,
} from "./whatsapp-summary";

function makeItem(overrides: Partial<MealItem> = {}): MealItem {
  return {
    id: "item-1",
    foodId: "taco:frango",
    name: "Peito de frango",
    source: "TACO",
    kind: "FOOD",
    state: "RAW",
    quantityG: 150,
    householdMeasure: "1 filé médio",
    preparation: "grelhado",
    calories: 240,
    protein: 45,
    carbohydrates: 0,
    fat: 5,
    ...overrides,
  };
}

function makeMeal(overrides: Partial<Meal> = {}): Meal {
  return {
    id: "meal-1",
    name: "Almoço",
    order: 2,
    time: "12:30",
    notes: null,
    target: null,
    items: [makeItem()],
    totals: null,
    ...overrides,
  };
}

function makeDiet(overrides: Partial<DietVersion> = {}): DietVersion {
  const macros = overrides.macros ?? {
    calories: 2200,
    protein: 165,
    carbohydrates: 250,
    fat: 60,
  };
  return {
    id: "diet-1",
    coachId: "coach-1",
    athleteId: "ath-1",
    objective: "CUTTING",
    macros,
    meals: [],
    totals: macros,
    warnings: [],
    status: "APPROVED",
    version: 3,
    previousVersionId: "diet-0",
    changeReason: "Ajuste após reavaliação",
    createdBy: "coach-1",
    updatedBy: "coach-1",
    createdAt: "2026-04-01T12:00:00Z",
    updatedAt: "2026-04-01T12:00:00Z",
    readOnly: false,
    deleted: false,
    ...overrides,
  };
}

const sampleEnergyBalance: EnergyBalance = {
  dietId: "diet-1",
  calories: 2200,
  tmbKcal: 1750,
  getKcal: 2650,
  balanceKcal: -450,
  balancePercent: -17,
  classification: "DEFICIT",
  basedOnAssessmentDate: "2026-03-31",
  weightKg: 80,
};

function makePlan(overrides: Partial<TrainingPlan> = {}): TrainingPlan {
  return {
    id: "plan-1",
    athleteId: "ath-1",
    periodizationId: "per-1",
    name: "Hipertrofia Bloco 1",
    description: "Foco em progressão de carga",
    version: 2,
    previousVersionId: "plan-0",
    status: "ACTIVE",
    createdAt: "2026-04-01T10:00:00Z",
    updatedAt: "2026-04-01T10:00:00Z",
    deleted: false,
    ...overrides,
  };
}

const samplePeriodization: Periodization = {
  id: "per-1",
  athleteId: "ath-1",
  name: "Macrociclo 2026",
  description: null,
  startDate: "2026-04-01",
  endDate: "2026-05-31",
  status: "ACTIVE",
  totalWeeks: 8,
  microcycles: [{ weekNumber: 1, type: "BASE", notes: null }],
  deleted: false,
};

function makeSession(overrides: Partial<TrainingSession> = {}): TrainingSession {
  return {
    id: "sess-1",
    periodizationId: "per-1",
    planId: "plan-1",
    athleteId: "ath-1",
    name: "Treino A — Superiores",
    description: null,
    weekNumber: 1,
    dayOfWeek: 1,
    status: "ACTIVE",
    exercises: [
      {
        id: "ex-1",
        exerciseId: "lib-1",
        exerciseName: "Supino reto",
        customExercise: false,
        orderIndex: 1,
        sets: 4,
        repetitions: 10,
        repsMin: 8,
        repsMax: 10,
        load: 80,
        intensityType: "RPE",
        intensityValue: 8,
        restSeconds: 120,
        notes: null,
        exerciseVersion: 1,
        newerVersionAvailable: false,
        currentExerciseId: null,
      },
    ],
    activityBlocks: [],
    deleted: false,
    ...overrides,
  };
}

function makeAssessment(overrides: Partial<Assessment> = {}): Assessment {
  return {
    id: "av-1",
    athleteId: "ath-1",
    assessmentDate: "2026-01-15",
    measurements: {
      weightKg: 82.5,
      heightCm: 178,
      bodyFatPercentage: 18.2,
      muscleMassKg: 38.4,
      waistCm: 88,
      hipCm: 98,
    },
    bmrEquation: "MIFFLIN_ST_JEOR",
    activityFactor: 1.55,
    metrics: {
      imc: 26,
      tmbKcal: 1780,
      getKcal: 2759,
      weightChangeKg: null,
      weightChangePercent: null,
    },
    createdAt: "2026-01-15T12:00:00Z",
    ...overrides,
  };
}

describe("formatDietSummary", () => {
  it("formats executive summary with energy balance and macros", () => {
    const text = formatDietSummary({
      diet: makeDiet({ meals: [makeMeal()] }),
      athleteName: "Maria Silva",
      energyBalance: sampleEnergyBalance,
      level: "executive",
    });

    expect(text).toContain("*Dieta v3* — Maria Silva");
    expect(text).toContain("Objetivo: Cutting | Status: Aprovada");
    expect(text).toContain("Calorias: 2.200 kcal");
    expect(text).toContain("GET estimado: 2.650 kcal");
    expect(text).toContain("Déficit");
    expect(text).toContain("31/03/2026");
    expect(text).toContain("Ajuste após reavaliação");
    expect(text).not.toContain("ATENÇÃO");
  });

  it("omits energy balance section when energyBalance is null/missing", () => {
    const text = formatDietSummary({
      diet: makeDiet(),
      energyBalance: null,
      level: "executive",
    });

    expect(text).not.toContain("Balanço Energético");
    expect(text).not.toContain("GET estimado");
  });

  it("warns explicitly when diet status is DRAFT or IN_REVIEW", () => {
    const draft = formatDietSummary({
      diet: makeDiet({ status: "DRAFT" }),
      level: "executive",
    });
    const review = formatDietSummary({
      diet: makeDiet({ status: "IN_REVIEW" }),
      level: "executive",
    });

    expect(draft).toContain("ATENÇÃO");
    expect(draft).toContain("Rascunho");
    expect(review).toContain("ATENÇÃO");
    expect(review).toContain("Em revisão");
  });

  it("formats full level with meals sorted by order and explicit RAW/AS_SERVED states", () => {
    const text = formatDietSummary({
      diet: makeDiet({
        meals: [
          makeMeal({
            id: "m2",
            order: 2,
            name: "Almoço",
            items: [makeItem({ state: "RAW", name: "Peito de frango" })],
          }),
          makeMeal({
            id: "m1",
            order: 1,
            name: "Café",
            time: "07:30",
            items: [
              makeItem({
                id: "i2",
                name: "Pão integral",
                state: "AS_SERVED",
                quantityG: 50,
                quantityUnit: "SLICE",
                quantityValue: 2,
                householdMeasure: null,
                preparation: null,
              }),
            ],
          }),
        ],
      }),
      level: "full",
    });

    expect(text.indexOf("1. Café")).toBeLessThan(text.indexOf("2. Almoço"));
    expect(text).toContain("(Como servido)");
    expect(text).toContain("(Cru)");
    expect(text).toContain("2 fatia(s) (50g)");
  });

  it("handles diet with no meals in full level", () => {
    const text = formatDietSummary({
      diet: makeDiet({ meals: [] }),
      level: "full",
    });

    expect(text).toContain("Nenhuma refeição detalhada nesta versão.");
  });

  it("formats shopping-list using buildShoppingList with (por dia do plano) and states", () => {
    const text = formatDietSummary({
      diet: makeDiet({
        meals: [
          makeMeal({
            items: [
              makeItem({ name: "Frango", state: "RAW", quantityG: 150 }),
              makeItem({ id: "i2", name: "Frango", state: "RAW", quantityG: 150 }),
              makeItem({
                id: "i3",
                name: "Whey",
                kind: "SUPPLEMENT_CALORIC",
                state: "AS_SERVED",
                quantityG: 30,
                householdMeasure: "1 scoop",
              }),
            ],
          }),
        ],
      }),
      level: "shopping-list",
    });

    expect(text).toContain("(por dia do plano)");
    expect(text).toContain("Frango (Cru): 300 g");
    expect(text).toContain("Suplementos calóricos (por dia do plano)");
    expect(text).toContain("Whey (Como servido): 30 g");
  });
});

describe("formatTrainingSummary", () => {
  it("formats executive summary and warns for DRAFT plans", () => {
    const text = formatTrainingSummary({
      plan: makePlan({ status: "DRAFT" }),
      periodization: samplePeriodization,
      sessions: [makeSession()],
      athleteName: "Carlos",
      level: "executive",
    });

    expect(text).toContain("*Plano de Treino — Hipertrofia Bloco 1 (v2)* — Carlos");
    expect(text).toContain("ATENÇÃO");
    expect(text).toContain("Rascunho");
    expect(text).toContain("Segunda-feira");
  });

  it("filters by weekNumber and avoids duplicating load when intensityType is ABSOLUTE_LOAD", () => {
    const s1 = makeSession({
      id: "s1",
      weekNumber: 1,
      exercises: [
        {
          id: "e1",
          exerciseId: "l1",
          exerciseName: "Agachamento livre",
          customExercise: false,
          orderIndex: 1,
          sets: 4,
          repetitions: 6,
          load: 100,
          intensityType: "ABSOLUTE_LOAD",
          intensityValue: 100,
          restSeconds: 180,
          notes: "Controlar excêntrica",
          exerciseVersion: 1,
          newerVersionAvailable: false,
          currentExerciseId: null,
        },
        {
          id: "e2",
          exerciseId: "l2",
          exerciseName: "Elevação lateral",
          customExercise: false,
          orderIndex: 2,
          sets: 3,
          repetitions: 12,
          load: 10,
          intensityType: "RIR",
          intensityValue: null,
          restSeconds: 60,
          notes: null,
          exerciseVersion: 1,
          newerVersionAvailable: false,
          currentExerciseId: null,
        },
      ],
    });
    const s2 = makeSession({ id: "s2", weekNumber: 2, name: "Treino B — Inferiores" });

    const text = formatTrainingSummary({
      plan: makePlan(),
      periodization: samplePeriodization,
      sessions: [s1, s2],
      weekNumber: 1,
      level: "full",
    });

    expect(text).toContain("Recorte: Semana 1 · Microciclo: Base");
    expect(text).toContain("Agachamento livre");
    expect(text).not.toContain("100 kg · Carga absoluta 100 kg");
    expect(text).toContain("Carga absoluta 100 kg");
    expect(text).toContain("Elevação lateral");
    expect(text).toContain("RIR");
    expect(text).not.toContain("Treino B — Inferiores");
  });
});

describe("formatAssessmentComparisonSummary", () => {
  it("orders chronologically without UTC date shift, uses pp for body fat, omits null rows", () => {
    const a1 = makeAssessment({
      id: "av-1",
      assessmentDate: "2026-01-01",
      measurements: {
        weightKg: 84,
        heightCm: 178,
        bodyFatPercentage: 20,
        muscleMassKg: null,
        waistCm: 90,
        hipCm: null,
      },
    });
    const a2 = makeAssessment({
      id: "av-2",
      assessmentDate: "2026-02-01",
      measurements: {
        weightKg: 81.5,
        heightCm: 178,
        bodyFatPercentage: 18,
        muscleMassKg: null,
        waistCm: 87,
        hipCm: null,
      },
    });
    const a3 = makeAssessment({
      id: "av-3",
      assessmentDate: "2026-03-01",
      measurements: {
        weightKg: 79,
        heightCm: 178,
        bodyFatPercentage: 16.5,
        muscleMassKg: null,
        waistCm: 84,
        hipCm: null,
      },
    });

    // Passa fora de ordem para validar ordenação cronológica.
    const text = formatAssessmentComparisonSummary({
      assessments: [a3, a1, a2],
      athleteName: "Ana",
      level: "full",
    });

    expect(text).toContain("Período: 01/01/2026 → 01/03/2026 (3 avaliação(ões))");
    expect(text).toContain("Peso: 84 kg → 81,5 kg → 79 kg (-5 kg)");
    expect(text).toContain("% de gordura: 20% → 18% → 16,5% (-3,5 pp)");
    expect(text).not.toContain("Massa muscular");
    expect(text).not.toContain("Quadril");
    expect(text).toContain("01/01/2026 | 01/02/2026 | 01/03/2026");
  });
});

describe("formatInviteNote", () => {
  it("builds invite note with full url and formatted expiration", () => {
    const note = formatInviteNote({
      athleteName: "João",
      email: "joao@example.com",
      invitePath: "/convite/abc-123",
      expiresAt: "2026-04-15T15:30:00Z",
    });

    expect(note).toContain("Olá João!");
    expect(note).toContain("joao@example.com");
    expect(note).toContain(`${window.location.origin}/convite/abc-123`);
    expect(note).toContain("Válido até:");
  });
});
