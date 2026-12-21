import {
  MicrocycleType,
  MuscleGroup,
  NonResistanceBlockType,
  PlanContentChange,
  SplitMuscleGroup,
  TrainingStatus,
  TrainingTechnique,
} from "@/lib/training";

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

export const DAY_OPTIONS = [
  { value: "1", label: "Segunda-feira" },
  { value: "2", label: "Terça-feira" },
  { value: "3", label: "Quarta-feira" },
  { value: "4", label: "Quinta-feira" },
  { value: "5", label: "Sexta-feira" },
  { value: "6", label: "Sábado" },
  { value: "7", label: "Domingo" },
];

export const STATUS_NEXT: Partial<Record<TrainingStatus, TrainingStatus>> = {
  DRAFT: "IN_REVIEW",
  IN_REVIEW: "ACTIVE",
  ACTIVE: "FINISHED",
};

export const PLAN_STATUS_LABEL: Record<TrainingStatus, string> = {
  DRAFT: "Rascunho",
  IN_REVIEW: "Em revisão",
  ACTIVE: "Ativo",
  SUPERSEDED: "Substituído",
  FINISHED: "Finalizado",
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

export const DAY_LABELS = Object.fromEntries(DAY_OPTIONS.map((day) => [day.value, day.label]));

export const MICROCYCLE_OPTIONS: { value: MicrocycleType; label: string }[] = [
  { value: "BASE", label: "Base" },
  { value: "SHOCK", label: "Choque" },
  { value: "DELOAD", label: "Deload" },
  { value: "REGENERATIVE", label: "Regenerativo" },
];

export const MICROCYCLE_LABELS: Record<MicrocycleType, string> = {
  BASE: "Base",
  SHOCK: "Choque",
  DELOAD: "Deload",
  REGENERATIVE: "Regenerativo",
};

export const SPLIT_MUSCLE_LABELS: Record<SplitMuscleGroup, string> = {
  ...MUSCLE_LABELS,
  GLUTEO_MAXIMO: "Glúteo máximo",
  GLUTEO_MEDIO: "Glúteo médio",
  CARDIO: "Cardio",
  ALONGAMENTO: "Alongamento",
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

export const BLOCK_TYPE_OPTIONS: { value: NonResistanceBlockType; label: string }[] = [
  { value: "CARDIO", label: "Cardio" },
  { value: "STRETCHING", label: "Alongamento" },
];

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
