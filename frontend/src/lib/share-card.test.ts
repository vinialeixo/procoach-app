import { describe, expect, it } from "vitest";
import type { Assessment } from "./assessments";
import type { DietVersion } from "./diets";
import type { TrainingPlan, TrainingSession } from "./training";
import {
  SHARE_CARD_HEIGHT,
  SHARE_CARD_WIDTH,
  buildShareCardSvg,
  escapeXml,
  getShareCardFilename,
} from "./share-card";

const baseDiet: DietVersion = {
  id: "diet-1",
  coachId: "coach-1",
  athleteId: "ath-1",
  objective: "CUTTING",
  macros: { calories: 2200, protein: 165, carbohydrates: 250, fat: 60 },
  meals: [],
  totals: { calories: 2200, protein: 165, carbohydrates: 250, fat: 60 },
  warnings: [],
  status: "APPROVED",
  version: 2,
  previousVersionId: null,
  changeReason: "Corte moderado & ajustes <fase 2>",
  createdBy: "coach-1",
  updatedBy: "coach-1",
  createdAt: "2026-04-01T10:00:00Z",
  updatedAt: "2026-04-01T10:00:00Z",
  readOnly: false,
  deleted: false,
};

const basePlan: TrainingPlan = {
  id: "plan-1",
  athleteId: "ath-1",
  periodizationId: "per-1",
  name: "Upper/Lower & Core",
  description: null,
  version: 3,
  previousVersionId: null,
  status: "ACTIVE",
  createdAt: "2026-04-01T10:00:00Z",
  updatedAt: "2026-04-01T10:00:00Z",
  deleted: false,
};

const baseSession: TrainingSession = {
  id: "s1",
  periodizationId: "per-1",
  planId: "plan-1",
  athleteId: "ath-1",
  name: "Treino A <Peito>",
  description: null,
  weekNumber: 1,
  dayOfWeek: 1,
  status: "ACTIVE",
  exercises: [],
  deleted: false,
};

const assessments: Assessment[] = [
  {
    id: "a1",
    athleteId: "ath-1",
    assessmentDate: "2026-01-10",
    measurements: {
      weightKg: 82,
      heightCm: 175,
      bodyFatPercentage: 19,
      muscleMassKg: null,
      waistCm: 88,
      hipCm: null,
    },
    bmrEquation: "MIFFLIN_ST_JEOR",
    activityFactor: 1.55,
    metrics: { imc: 26.8, tmbKcal: 1700, getKcal: 2635, weightChangeKg: null, weightChangePercent: null },
    createdAt: "2026-01-10T00:00:00Z",
  },
  {
    id: "a2",
    athleteId: "ath-1",
    assessmentDate: "2026-03-10",
    measurements: {
      weightKg: 78.5,
      heightCm: 175,
      bodyFatPercentage: 16.5,
      muscleMassKg: null,
      waistCm: 84,
      hipCm: null,
    },
    bmrEquation: "MIFFLIN_ST_JEOR",
    activityFactor: 1.55,
    metrics: { imc: 25.6, tmbKcal: 1660, getKcal: 2573, weightChangeKg: -3.5, weightChangePercent: -4.3 },
    createdAt: "2026-03-10T00:00:00Z",
  },
];

describe("share-card", () => {
  it("escapes XML special characters safely", () => {
    expect(escapeXml(`A & B <C> "D" 'E'`)).toBe(
      "A &amp; B &lt;C&gt; &quot;D&quot; &apos;E&apos;"
    );
  });

  it("builds a 4:5 (1080x1350) diet card SVG with escaped content and real macros", () => {
    const svg = buildShareCardSvg({
      kind: "diet",
      diet: baseDiet,
      athleteName: `Lucas & "Ana"`,
      deltaKcal: -200,
    });

    expect(svg).toContain(`width="${SHARE_CARD_WIDTH}"`);
    expect(svg).toContain(`height="${SHARE_CARD_HEIGHT}"`);
    expect(svg).toContain("DIETA v2");
    expect(svg).toContain("2.200");
    expect(svg).toContain("165g");
    expect(svg).toContain("250g");
    expect(svg).toContain("60g");
    expect(svg).toContain("Lucas &amp; &quot;Ana&quot;");
    expect(svg).toContain("Corte moderado &amp; ajustes &lt;fase 2&gt;");
    expect(svg).toContain("procoach.app");
  });

  it("builds a training card SVG with session preview and escaped names", () => {
    const svg = buildShareCardSvg({
      kind: "training",
      plan: basePlan,
      sessions: [baseSession],
      athleteName: "Marcos",
      weekNumber: 1,
    });

    expect(svg).toContain("TREINO v3");
    expect(svg).toContain("Upper/Lower &amp; Core");
    expect(svg).toContain("Treino A &lt;Peito&gt;");
  });

  it("builds an assessment comparison card omitting null metrics", () => {
    const svg = buildShareCardSvg({
      kind: "assessment",
      assessments,
      athleteName: "Julia",
    });

    expect(svg).toContain("10/01/2026 → 10/03/2026");
    expect(svg).toContain("78,5 kg");
    expect(svg).toContain("-3,5 kg");
    expect(svg).toContain("-2,5 pp");
    expect(svg).not.toContain("MASSA MUSCULAR");
  });

  it("returns domain-specific PNG filenames", () => {
    expect(getShareCardFilename({ kind: "diet", diet: baseDiet })).toBe("procoach-dieta-v2.png");
    expect(getShareCardFilename({ kind: "training", plan: basePlan, sessions: [] })).toBe(
      "procoach-treino-v3.png"
    );
    expect(getShareCardFilename({ kind: "assessment", assessments })).toBe(
      "procoach-comparativo-avaliacoes.png"
    );
  });
});
