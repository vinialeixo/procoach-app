import { describe, expect, it } from "vitest";
import type { Assessment } from "./assessments";
import type { EnergyBalance } from "./diets";
import {
  buildAthleteJourneyLinks,
  buildClinicalMetrics,
  findLatestAssessment,
} from "./clinical-context";

const sampleAssessment: Assessment = {
  id: "ass-1",
  athleteId: "ath-1",
  assessmentDate: "2026-12-10",
  measurements: {
    weightKg: 78.4,
    heightCm: 178,
    bodyFatPercentage: 12.5,
    muscleMassKg: 62.1,
    waistCm: 80,
    hipCm: 96,
  },
  bmrEquation: "MIFFLIN_ST_JEOR",
  activityFactor: 1.55,
  metrics: {
    imc: 24.7,
    tmbKcal: 1780,
    getKcal: 2759,
    weightChangeKg: -0.6,
    weightChangePercent: -0.8,
  },
  createdAt: "2026-12-10T10:00:00Z",
};

const sampleEnergy: EnergyBalance = {
  dietId: "diet-1",
  calories: 2450,
  tmbKcal: 1780,
  neatKcal: 700,
  tefKcal: 220,
  trainingKcal: 250,
  getKcal: 2950,
  balanceKcal: -500,
  balancePercent: -16.9,
  classification: "DEFICIT",
  basedOnAssessmentDate: "2026-12-10",
  weightKg: 78.4,
};

describe("clinical-context (T-124 / #266)", () => {
  it("seleciona a avaliação cronologicamente mais recente", () => {
    const older: Assessment = {
      ...sampleAssessment,
      id: "ass-0",
      assessmentDate: "2026-11-01",
    };
    expect(findLatestAssessment([older, sampleAssessment])?.id).toBe("ass-1");
    expect(findLatestAssessment([])).toBeNull();
  });

  it("formata peso, IMC, TMB, GCDT integrado e gasto semanal de treino", () => {
    const metrics = buildClinicalMetrics(sampleAssessment, sampleEnergy, ["Sessões: 4"]);
    expect(metrics).toEqual([
      "Peso: 78,4 kg",
      "IMC: 24,7",
      "TMB: 1.780 kcal",
      "GCDT: 2.950 kcal/dia",
      "Treino: 1.750 kcal/sem",
      "Sessões: 4",
    ]);
  });

  it("exibe estado limpo quando ainda não há avaliação física", () => {
    expect(buildClinicalMetrics(null)).toEqual(["Sem avaliação física registrada"]);
  });

  it("gera links de jornada clínica preservando o athleteId", () => {
    const links = buildAthleteJourneyLinks("ath-1", "treino");
    expect(links.map((l) => l.label)).toEqual(["Ficha", "Avaliações", "Treino", "Dieta"]);
    expect(links.find((l) => l.label === "Treino")?.active).toBe(true);
    expect(links.every((l) => l.to.includes("ath-1"))).toBe(true);
  });
});
