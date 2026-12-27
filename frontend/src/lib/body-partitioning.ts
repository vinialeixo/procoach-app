import type { Assessment } from "./assessments";
import type { DietVersion } from "./diets";
import { OBJECTIVE_LABEL } from "./diets";
import type { TrainingPlan } from "./training";

export type BodyPartitioningSummary = {
  daysBetween: number;
  weeksBetween: number;
  weightChangeKg: number;
  weeklyWeightChangeKg: number | null;
  weeklyWeightChangePercent: number | null;
  fatMassFromKg: number | null;
  fatMassToKg: number | null;
  fatMassChangeKg: number | null;
  leanMassFromKg: number | null;
  leanMassToKg: number | null;
  leanMassChangeKg: number | null;
  leanSource: "MUSCLE_MASS" | "FFM_ESTIMATE" | null;
  leanLossSharePercent: number | null;
  catabolismWarning: boolean;
  waistToHeightFrom: number | null;
  waistToHeightTo: number | null;
  waistToHeightChange: number | null;
};

function round(value: number, decimals = 1): number {
  const factor = 10 ** decimals;
  const rounded = Math.round(value * factor) / factor;
  return Object.is(rounded, -0) || rounded === 0 ? 0 : rounded;
}

function daysBetweenIso(fromIso: string, toIso: string): number {
  const [fy, fm, fd] = fromIso.slice(0, 10).split("-").map(Number);
  const [ty, tm, td] = toIso.slice(0, 10).split("-").map(Number);
  const fromUtc = Date.UTC(fy, fm - 1, fd);
  const toUtc = Date.UTC(ty, tm - 1, td);
  return Math.round((toUtc - fromUtc) / (1000 * 60 * 60 * 24));
}

/**
 * Calcula a Síntese de Particionamento Corporal entre duas avaliações (from -> to).
 * Determinístico e seguro com campos opcionais nulos (%GC, massa muscular, cintura).
 */
export function computeBodyPartitioning(
  from: Assessment,
  to: Assessment
): BodyPartitioningSummary {
  const daysBetween = daysBetweenIso(from.assessmentDate, to.assessmentDate);
  const weeksBetween = daysBetween > 0 ? round(daysBetween / 7, 2) : 0;

  const weightFrom = from.measurements.weightKg;
  const weightTo = to.measurements.weightKg;
  const weightChangeKg = round(weightTo - weightFrom, 1);

  const weeklyWeightChangeKg =
    daysBetween > 0 ? round(weightChangeKg / (daysBetween / 7), 2) : null;
  const weeklyWeightChangePercent =
    daysBetween > 0 && weightFrom > 0
      ? round(((weightTo - weightFrom) / weightFrom) * 100 / (daysBetween / 7), 2)
      : null;

  const hasBfBoth =
    from.measurements.bodyFatPercentage != null &&
    to.measurements.bodyFatPercentage != null;

  const fatMassFromKg = hasBfBoth
    ? round(weightFrom * ((from.measurements.bodyFatPercentage as number) / 100), 1)
    : null;
  const fatMassToKg = hasBfBoth
    ? round(weightTo * ((to.measurements.bodyFatPercentage as number) / 100), 1)
    : null;
  const fatMassChangeKg =
    fatMassFromKg != null && fatMassToKg != null
      ? round(fatMassToKg - fatMassFromKg, 1)
      : null;

  const hasMuscleBoth =
    from.measurements.muscleMassKg != null &&
    to.measurements.muscleMassKg != null;

  let leanMassFromKg: number | null = null;
  let leanMassToKg: number | null = null;
  let leanMassChangeKg: number | null = null;
  let leanSource: "MUSCLE_MASS" | "FFM_ESTIMATE" | null = null;

  if (hasMuscleBoth) {
    leanMassFromKg = round(from.measurements.muscleMassKg as number, 1);
    leanMassToKg = round(to.measurements.muscleMassKg as number, 1);
    leanMassChangeKg = round(leanMassToKg - leanMassFromKg, 1);
    leanSource = "MUSCLE_MASS";
  } else if (hasBfBoth && fatMassFromKg != null && fatMassToKg != null) {
    leanMassFromKg = round(weightFrom - fatMassFromKg, 1);
    leanMassToKg = round(weightTo - fatMassToKg, 1);
    leanMassChangeKg = round(leanMassToKg - leanMassFromKg, 1);
    leanSource = "FFM_ESTIMATE";
  }

  let leanLossSharePercent: number | null = null;
  if (weightChangeKg < 0 && leanMassChangeKg != null && leanMassChangeKg < 0) {
    leanLossSharePercent = round(
      Math.min(100, (Math.abs(leanMassChangeKg) / Math.abs(weightChangeKg)) * 100),
      0
    );
  }

  const catabolismWarning =
    (leanLossSharePercent != null && leanLossSharePercent > 25) ||
    (weeklyWeightChangePercent != null && weeklyWeightChangePercent < -1.2);

  const hasWaistFrom =
    from.measurements.waistCm != null && from.measurements.heightCm > 0;
  const hasWaistTo =
    to.measurements.waistCm != null && to.measurements.heightCm > 0;

  const waistToHeightFrom = hasWaistFrom
    ? round((from.measurements.waistCm as number) / from.measurements.heightCm, 2)
    : null;
  const waistToHeightTo = hasWaistTo
    ? round((to.measurements.waistCm as number) / to.measurements.heightCm, 2)
    : null;
  const waistToHeightChange =
    waistToHeightFrom != null && waistToHeightTo != null
      ? round(waistToHeightTo - waistToHeightFrom, 2)
      : null;

  return {
    daysBetween,
    weeksBetween,
    weightChangeKg,
    weeklyWeightChangeKg,
    weeklyWeightChangePercent,
    fatMassFromKg,
    fatMassToKg,
    fatMassChangeKg,
    leanMassFromKg,
    leanMassToKg,
    leanMassChangeKg,
    leanSource,
    leanLossSharePercent,
    catabolismWarning,
    waistToHeightFrom,
    waistToHeightTo,
    waistToHeightChange,
  };
}

export type ProtocolMilestone = {
  id: string;
  kind: "DIET" | "TRAINING";
  label: string;
  detail: string;
  effectiveDate: string; // yyyy-mm-dd
  chartDateLabel: string; // alinhado ao eixo X do gráfico
};

export type ChartPointRef = {
  isoDate: string;
  date: string;
};

function findClosestChartDate(isoDate: string, points: ChartPointRef[]): string | null {
  if (points.length === 0) return null;
  // Escolhe o primeiro ponto >= data do protocolo, ou o último se for posterior
  const match = points.find((p) => p.isoDate >= isoDate);
  return (match ?? points[points.length - 1]).date;
}

/**
 * Mapeia marcos de intervenção (Dieta e Plano de Treino) sobre o eixo temporal
 * do gráfico Causa × Efeito. Nunca expõe rascunhos/em revisão ao atleta.
 */
export function buildProtocolMilestones(
  points: ChartPointRef[],
  diets: DietVersion[],
  plans: TrainingPlan[],
  athleteOnly: boolean
): ProtocolMilestone[] {
  if (points.length === 0) return [];

  const milestones: ProtocolMilestone[] = [];

  for (const diet of diets) {
    if (diet.deleted) continue;
    if (diet.status !== "APPROVED" && diet.status !== "ARCHIVED") {
      if (athleteOnly) continue;
      continue;
    }
    const isoDate = diet.createdAt.slice(0, 10);
    const chartDateLabel = findClosestChartDate(isoDate, points);
    if (!chartDateLabel) continue;
    milestones.push({
      id: `diet-${diet.id}`,
      kind: "DIET",
      label: `Dieta v${diet.version}`,
      detail: `${Math.round(diet.macros.calories).toLocaleString("pt-BR")} kcal · ${OBJECTIVE_LABEL[diet.objective]}`,
      effectiveDate: isoDate,
      chartDateLabel,
    });
  }

  for (const plan of plans) {
    if (plan.status !== "ACTIVE" && plan.status !== "FINISHED") {
      if (athleteOnly) continue;
      continue;
    }
    const isoDate = (plan.createdAt ?? "").slice(0, 10);
    if (!isoDate) continue;
    const chartDateLabel = findClosestChartDate(isoDate, points);
    if (!chartDateLabel) continue;
    milestones.push({
      id: `plan-${plan.id}`,
      kind: "TRAINING",
      label: `Plano v${plan.version}`,
      detail: plan.name,
      effectiveDate: isoDate,
      chartDateLabel,
    });
  }

  return milestones.sort((a, b) => a.effectiveDate.localeCompare(b.effectiveDate));
}
