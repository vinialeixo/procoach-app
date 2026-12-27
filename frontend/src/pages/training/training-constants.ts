import {
  MuscleGroup,
  NonResistanceBlockType,
  PlanContentChange,
  SplitMuscleGroup,
  TrainingStatus,
} from "@/lib/training";
import {
  BLOCK_TYPE_LABELS,
  DAY_LABELS,
  DAY_OPTIONS,
  MICROCYCLE_LABELS,
  PLAN_STATUS_LABEL,
  TECHNIQUE_LABELS,
  TECHNIQUE_OPTIONS,
  formatDate,
} from "@/lib/training-labels";

export {
  BLOCK_TYPE_LABELS,
  DAY_LABELS,
  DAY_OPTIONS,
  MICROCYCLE_LABELS,
  PLAN_STATUS_LABEL,
  TECHNIQUE_LABELS,
  TECHNIQUE_OPTIONS,
  formatDate,
};

export const MUSCLE_LABELS: Record<MuscleGroup, string> = {
  PEITO: "Peito",
  COSTAS: "Costas",
  OMBROS: "Ombros",
  BICEPS: "Bíceps",
  TRICEPS: "Tríceps",
  ANTEBRACO: "Antebraço",
  QUADRICEPS: "Quadríceps",
  POSTERIOR_DE_COXA: "Posterior de coxa",
  GLUTEOS: "Glúteos",
  ADUTORES: "Adutores",
  ABDUTORES: "Abdutores",
  PANTURRILHA: "Panturrilha",
  ABDOMEN: "Abdômen",
  LOMBAR: "Lombar",
  TRAPECIO: "Trapézio",
  FOREARM: "Antebraço",
};

export const EQUIPMENT_LABELS: Record<string, string> = {
  BARRA_LIVRE: "Barra livre",
  HALTERES: "Halteres",
  MAQUINA: "Máquina",
  CROSSOVER: "Crossover",
  POLIA: "Polia",
  BANCO: "Banco",
  PESO_CORPORAL: "Peso corporal",
  KETTLEBELL: "Kettlebell",
  BOLA_SUICA: "Bola suíça",
  ELASTICO: "Elástico",
  SMITH: "Smith",
  OUTRO: "Outro",
};

export const INTENSITY_OPTIONS = [
  { value: "RPE", label: "RPE" },
  { value: "RIR", label: "RIR" },
  { value: "PERCENT_1RM", label: "% de 1RM" },
  { value: "ABSOLUTE_LOAD", label: "Carga absoluta" },
];

export const STATUS_NEXT: Partial<Record<TrainingStatus, TrainingStatus>> = {
  DRAFT: "IN_REVIEW",
  IN_REVIEW: "ACTIVE",
  ACTIVE: "FINISHED",
};

export const STATUS_ACTION: Record<TrainingStatus, string> = {
  DRAFT: "Voltar para rascunho",
  IN_REVIEW: "Enviar para revisão",
  ACTIVE: "Ativar",
  SUPERSEDED: "Substituir",
  FINISHED: "Finalizar",
};

export const PLAN_STATUS_ACTION: Record<TrainingStatus, string> = {
  DRAFT: "Voltar para rascunho",
  IN_REVIEW: "Enviar para revisão",
  ACTIVE: "Publicar versão",
  SUPERSEDED: "Substituir versão",
  FINISHED: "Finalizar versão",
};

export const CHANGE_LABEL: Record<PlanContentChange, string> = {
  ADDED: "Nova",
  REMOVED: "Removida",
  CHANGED: "Alterada",
  UNCHANGED: "Sem mudanças",
};

export const MICROCYCLE_OPTIONS: { value: "BASE" | "SHOCK" | "DELOAD" | "REGENERATIVE"; label: string }[] = [
  { value: "BASE", label: "Base" },
  { value: "SHOCK", label: "Choque" },
  { value: "DELOAD", label: "Deload" },
  { value: "REGENERATIVE", label: "Regenerativo" },
];

export const SPLIT_MUSCLE_LABELS: Record<SplitMuscleGroup, string> = {
  ...MUSCLE_LABELS,
  GLUTEO_MAXIMO: "Glúteo máximo",
  GLUTEO_MEDIO: "Glúteo médio",
  CARDIO: "Cardio",
  ALONGAMENTO: "Alongamento",
};

export const BLOCK_TYPE_OPTIONS: { value: NonResistanceBlockType; label: string }[] = [
  { value: "CARDIO", label: "Cardio" },
  { value: "STRETCHING", label: "Alongamento" },
];

export function movePrescription(ids: string[], index: number, offset: number) {
  const next = [...ids];
  const targetIndex = index + offset;
  if (targetIndex < 0 || targetIndex >= next.length) return next;
  [next[index], next[targetIndex]] = [next[targetIndex], next[index]];
  return next;
}

export function errorMessage(error: unknown, fallback: string) {
  if (error && typeof error === "object" && "response" in error) {
    const status = (error as { response?: { status?: number } }).response?.status;
    if (status === 401) return "Sua sessão expirou. Entre novamente para continuar.";
    if (status === 403) return "Você não tem acesso a este conteúdo.";
    if (status === 409) return "O estado mudou no servidor. Atualize os dados e tente novamente.";
  }
  return fallback;
}
