import type { Assessment } from "./assessments";
import type { EnergyBalance } from "./diets";

export function findLatestAssessment(
  assessments: Assessment[] | undefined | null
): Assessment | null {
  if (!assessments || assessments.length === 0) return null;
  const sorted = [...assessments].sort(
    (a, b) =>
      b.assessmentDate.localeCompare(a.assessmentDate) ||
      b.createdAt.localeCompare(a.createdAt)
  );
  return sorted[0] ?? null;
}

function fmt(value: number, maxDecimals = 1): string {
  return value.toLocaleString("pt-BR", {
    minimumFractionDigits: 0,
    maximumFractionDigits: maxDecimals,
  });
}

/**
 * Formata de forma consistente o cabeçalho clínico (ProtocolLineageBar) em
 * Ficha, Avaliação, Treino e Dieta — exibindo peso, IMC, TMB, GCDT integrado
 * (ou GET da avaliação quando não há balanço integrado) e gasto semanal de
 * treino (sem inventar campos ausentes no backend).
 */
export function buildClinicalMetrics(
  latestAssessment: Assessment | null | undefined,
  energyBalance?: EnergyBalance | null,
  extras?: string[]
): string[] {
  const metrics: string[] = [];

  if (latestAssessment) {
    const weight = energyBalance?.weightKg ?? latestAssessment.measurements.weightKg;
    const imc = latestAssessment.metrics.imc;
    const tmb = energyBalance?.tmbKcal ?? latestAssessment.metrics.tmbKcal;
    const hasIntegratedGet = energyBalance?.getKcal != null;
    const gcdt = hasIntegratedGet
      ? energyBalance.getKcal
      : latestAssessment.metrics.getKcal;

    metrics.push(`Peso: ${fmt(weight)} kg`);
    metrics.push(`IMC: ${imc != null ? fmt(imc) : "—"}`);
    metrics.push(`TMB: ${tmb != null ? `${fmt(Math.round(tmb), 0)} kcal` : "—"}`);
    metrics.push(
      `${hasIntegratedGet ? "GCDT" : "GET"}: ${
        gcdt != null ? `${fmt(Math.round(gcdt), 0)} kcal/dia` : "—"
      }`
    );

    if (energyBalance?.trainingKcal != null) {
      if (energyBalance.trainingKcal > 0) {
        metrics.push(`Treino: ${fmt(Math.round(energyBalance.trainingKcal * 7), 0)} kcal/sem`);
      } else {
        metrics.push("Treino: 0 kcal/sem");
      }
    } else {
      metrics.push("Treino: —");
    }
  } else {
    metrics.push("Sem avaliação física registrada");
  }

  if (extras && extras.length > 0) {
    metrics.push(...extras);
  }

  return metrics;
}

export type JourneyLink = {
  label: string;
  to: string;
  active?: boolean;
};

export function buildAthleteJourneyLinks(
  athleteId: string,
  active: "ficha" | "avaliacoes" | "treino" | "dieta" | "checkins"
): JourneyLink[] {
  return [
    { label: "Ficha", to: `/coach/athletes/${athleteId}`, active: active === "ficha" },
    {
      label: "Avaliações",
      to: `/coach/athletes/${athleteId}?tab=avaliacoes`,
      active: active === "avaliacoes",
    },
    {
      label: "Treino",
      to: `/coach/training?athlete=${athleteId}`,
      active: active === "treino",
    },
    {
      label: "Dieta",
      to: `/coach/athletes/${athleteId}?tab=dietas`,
      active: active === "dieta",
    },
  ];
}
