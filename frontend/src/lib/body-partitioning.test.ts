import { describe, expect, it } from "vitest";
import type { Assessment } from "./assessments";
import type { DietVersion } from "./diets";
import type { TrainingPlan } from "./training";
import {
  buildProtocolMilestones,
  computeBodyPartitioning,
} from "./body-partitioning";

function makeAssessment(overrides: Partial<Assessment> & {
  assessmentDate: string;
  weightKg: number;
  heightCm?: number;
  bodyFatPercentage?: number | null;
  muscleMassKg?: number | null;
  waistCm?: number | null;
}): Assessment {
  return {
    id: overrides.id ?? overrides.assessmentDate,
    athleteId: "ath-1",
    assessmentDate: overrides.assessmentDate,
    measurements: {
      weightKg: overrides.weightKg,
      heightCm: overrides.heightCm ?? 178,
      bodyFatPercentage: overrides.bodyFatPercentage ?? null,
      muscleMassKg: overrides.muscleMassKg ?? null,
      waistCm: overrides.waistCm ?? null,
      hipCm: null,
    },
    bmrEquation: "MIFFLIN_ST_JEOR",
    activityFactor: 1.55,
    metrics: {
      imc: null,
      tmbKcal: null,
      getKcal: null,
      weightChangeKg: null,
      weightChangePercent: null,
    },
    createdAt: `${overrides.assessmentDate}T10:00:00Z`,
  };
}

describe("body-partitioning (#316)", () => {
  it("detecta cutting saudável (perda majoritária de gordura)", () => {
    const from = makeAssessment({
      assessmentDate: "2026-10-01",
      weightKg: 84,
      bodyFatPercentage: 18,
      muscleMassKg: 64,
      waistCm: 88,
    });
    const to = makeAssessment({
      assessmentDate: "2026-11-12", // 42 dias = 6 semanas
      weightKg: 81,
      bodyFatPercentage: 15,
      muscleMassKg: 63.7,
      waistCm: 84,
    });

    const summary = computeBodyPartitioning(from, to);
    expect(summary.daysBetween).toBe(42);
    expect(summary.weeksBetween).toBe(6);
    expect(summary.weightChangeKg).toBe(-3);
    expect(summary.weeklyWeightChangeKg).toBe(-0.5);
    expect(summary.leanSource).toBe("MUSCLE_MASS");
    expect(summary.leanMassChangeKg).toBe(-0.3);
    expect(summary.leanLossSharePercent).toBe(10);
    expect(summary.catabolismWarning).toBe(false);
    expect(summary.waistToHeightFrom).toBe(0.49);
    expect(summary.waistToHeightTo).toBe(0.47);
  });

  it("aciona alerta de catabolismo quando perda magra > 25% ou > 1.2%/sem", () => {
    const from = makeAssessment({
      assessmentDate: "2026-10-01",
      weightKg: 80,
      bodyFatPercentage: 15,
      muscleMassKg: 62,
    });
    const to = makeAssessment({
      assessmentDate: "2026-10-15", // 2 semanas
      weightKg: 76,
      bodyFatPercentage: 14,
      muscleMassKg: 60,
    });

    const summary = computeBodyPartitioning(from, to);
    expect(summary.leanLossSharePercent).toBe(50);
    expect(summary.catabolismWarning).toBe(true);
  });

  it("estima massa magra via FFM quando %GC existe e massa muscular não foi registrada", () => {
    const from = makeAssessment({
      assessmentDate: "2026-10-01",
      weightKg: 80,
      bodyFatPercentage: 20, // 16kg gordura / 64kg magra
    });
    const to = makeAssessment({
      assessmentDate: "2026-11-01",
      weightKg: 80,
      bodyFatPercentage: 17, // 13.6kg gordura / 66.4kg magra
    });

    const summary = computeBodyPartitioning(from, to);
    expect(summary.leanSource).toBe("FFM_ESTIMATE");
    expect(summary.fatMassChangeKg).toBe(-2.4);
    expect(summary.leanMassChangeKg).toBe(2.4);
    expect(summary.catabolismWarning).toBe(false);
  });

  it("lida com campos opcionais nulos e mesmo dia sem erro", () => {
    const from = makeAssessment({ assessmentDate: "2026-10-01", weightKg: 75 });
    const to = makeAssessment({ assessmentDate: "2026-10-01", weightKg: 75 });

    const summary = computeBodyPartitioning(from, to);
    expect(summary.daysBetween).toBe(0);
    expect(summary.weeklyWeightChangeKg).toBeNull();
    expect(summary.fatMassChangeKg).toBeNull();
    expect(summary.leanMassChangeKg).toBeNull();
    expect(summary.waistToHeightChange).toBeNull();
    expect(summary.catabolismWarning).toBe(false);
  });

  it("filtra rascunhos e alinha marcos de protocolo no gráfico Causa × Efeito", () => {
    const points = [
      { isoDate: "2026-10-01", date: "01/10/26" },
      { isoDate: "2026-11-01", date: "01/11/26" },
    ];
    const diets = [
      {
        id: "d-1",
        version: 1,
        status: "APPROVED",
        objective: "CUTTING",
        macros: { calories: 2200, protein: 170, carbohydrates: 210, fat: 65 },
        createdAt: "2026-10-12T10:00:00Z",
        deleted: false,
      },
      {
        id: "d-2",
        version: 2,
        status: "DRAFT",
        objective: "CUTTING",
        macros: { calories: 2000, protein: 170, carbohydrates: 170, fat: 60 },
        createdAt: "2026-10-20T10:00:00Z",
        deleted: false,
      },
    ] as DietVersion[];
    const plans = [
      {
        id: "p-1",
        version: 2,
        status: "ACTIVE",
        name: "Upper / Lower",
        createdAt: "2026-10-01T10:00:00Z",
      },
    ] as TrainingPlan[];

    const milestones = buildProtocolMilestones(points, diets, plans);
    expect(milestones).toHaveLength(2);
    expect(milestones[0].label).toBe("Plano v2");
    expect(milestones[0].chartDateLabel).toBe("01/10/26");
    expect(milestones[0].afterLatestAssessment).toBe(false);
    expect(milestones[1].label).toBe("Dieta v1");
    expect(milestones[1].chartDateLabel).toBe("01/11/26");
    expect(milestones[1].afterLatestAssessment).toBe(false);
  });

  it("marca protocolos posteriores à última avaliação sem colapsá-los no gráfico", () => {
    const points = [
      { isoDate: "2026-10-01", date: "01/10/26" },
      { isoDate: "2026-10-15", date: "15/10/26" },
    ];
    const diets = [
      {
        id: "d-after",
        version: 2,
        status: "APPROVED",
        objective: "HYPERTROPHY",
        macros: { calories: 2950, protein: 180, carbohydrates: 350, fat: 80 },
        createdAt: "2026-10-20T10:00:00Z",
        deleted: false,
      },
    ] as DietVersion[];
    const plans = [
      {
        id: "p-sup",
        version: 1,
        status: "SUPERSEDED",
        name: "Base",
        createdAt: "2026-10-05T10:00:00Z",
      },
    ] as TrainingPlan[];

    const milestones = buildProtocolMilestones(points, diets, plans);
    expect(milestones).toHaveLength(2);
    expect(milestones[0].label).toBe("Plano v1");
    expect(milestones[0].chartDateLabel).toBe("15/10/26");
    expect(milestones[1].label).toBe("Dieta v2");
    expect(milestones[1].chartDateLabel).toBeNull();
    expect(milestones[1].afterLatestAssessment).toBe(true);
  });
});
