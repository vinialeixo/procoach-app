import type {
  MicrocycleType,
  NonResistanceBlockType,
  TrainingStatus,
  TrainingTechnique,
} from "./training";

/**
 * Mapas puros de rótulos e formatação de data para o módulo de treino.
 * Extraídos de `pages/training/training-constants.ts` para que `src/lib/*`
 * nunca importe de `src/pages/*`.
 */

export const DAY_OPTIONS = [
  { value: "1", label: "Segunda-feira" },
  { value: "2", label: "Terça-feira" },
  { value: "3", label: "Quarta-feira" },
  { value: "4", label: "Quinta-feira" },
  { value: "5", label: "Sexta-feira" },
  { value: "6", label: "Sábado" },
  { value: "7", label: "Domingo" },
];

export const DAY_LABELS: Record<string, string> = Object.fromEntries(
  DAY_OPTIONS.map((day) => [day.value, day.label])
);

export const PLAN_STATUS_LABEL: Record<TrainingStatus, string> = {
  DRAFT: "Rascunho",
  IN_REVIEW: "Em revisão",
  ACTIVE: "Ativo",
  SUPERSEDED: "Substituído",
  FINISHED: "Finalizado",
};

export const MICROCYCLE_LABELS: Record<MicrocycleType, string> = {
  BASE: "Base",
  SHOCK: "Choque",
  DELOAD: "Deload",
  REGENERATIVE: "Regenerativo",
};

export const TECHNIQUE_OPTIONS: { value: TrainingTechnique; label: string }[] = [
  { value: "STRAIGHT_SET", label: "Série tradicional" },
  { value: "DROP_SET", label: "Drop-set" },
  { value: "BI_SET", label: "Bi-set" },
  { value: "TRI_SET", label: "Tri-set" },
  { value: "SUPER_SET", label: "Super-set" },
  { value: "REST_PAUSE", label: "Rest-pause" },
  { value: "MYO_REPS", label: "Myo-reps" },
  { value: "CLUSTER_SET", label: "Cluster-set" },
  { value: "FST7", label: "FST-7" },
  { value: "PYRAMID", label: "Pirâmide" },
];

export const TECHNIQUE_LABELS: Record<TrainingTechnique, string> = Object.fromEntries(
  TECHNIQUE_OPTIONS.map((opt) => [opt.value, opt.label])
) as Record<TrainingTechnique, string>;

export const BLOCK_TYPE_LABELS: Record<NonResistanceBlockType, string> = {
  CARDIO: "Cardio",
  STRETCHING: "Alongamento",
};

export function formatDate(date: string | null) {
  if (!date) return "Data não informada";
  return new Intl.DateTimeFormat("pt-BR", { dateStyle: "medium", timeZone: "UTC" }).format(
    new Date(`${date}T00:00:00Z`)
  );
}
