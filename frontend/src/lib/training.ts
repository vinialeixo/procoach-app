import { useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { apiClient } from "./api-client";

/**
 * Coach training module (T-040).
 *
 * Interface for screens: athlete -> periodization -> plan version -> sessions
 * -> exercise prescriptions. HTTP paths, backend DTOs and query invalidation
 * stay here so pages do not need to know the transport contract.
 *
 * The training controllers are mounted under /api/training and /api/library,
 * while the rest of this frontend uses /api/v1. Keep the authenticated
 * apiClient adapter (including its 401 handling), overriding only its base URL
 * for these routes. VITE_API_BASE_URL may point either at the server root or
 * at its /api/v1 prefix.
 */

const configuredApiBase = import.meta.env.VITE_API_BASE_URL;
const apiRootBaseURL = configuredApiBase
  ? configuredApiBase.replace(/\/api\/v1\/?$/, "") || "/"
  : "/";

export const MUSCLE_GROUPS = [
  "PEITO",
  "COSTAS",
  "OMBROS",
  "BICEPS",
  "TRICEPS",
  "ANTEBRACO",
  "QUADRICEPS",
  "POSTERIOR_DE_COXA",
  "GLUTEOS",
  "ADUTORES",
  "ABDUTORES",
  "PANTURRILHA",
  "ABDOMEN",
  "LOMBAR",
  "TRAPECIO",
  "FOREARM",
] as const;

export type MuscleGroup = (typeof MUSCLE_GROUPS)[number];

export const EQUIPMENT_TYPES = [
  "BARRA_LIVRE",
  "HALTERES",
  "MAQUINA",
  "CROSSOVER",
  "POLIA",
  "BANCO",
  "PESO_CORPORAL",
  "KETTLEBELL",
  "BOLA_SUICA",
  "ELASTICO",
  "SMITH",
  "OUTRO",
] as const;

export type EquipmentType = (typeof EQUIPMENT_TYPES)[number];
export type TrainingStatus = "DRAFT" | "IN_REVIEW" | "ACTIVE" | "SUPERSEDED" | "FINISHED";
export type IntensityType = "PERCENT_1RM" | "RPE" | "RIR" | "ABSOLUTE_LOAD";

/** T-119 — tipos de microciclo semanal da periodização. */
export type MicrocycleType = "BASE" | "SHOCK" | "DELOAD" | "REGENERATIVE";

/** T-119 — grupos musculares e focos usados no split semanal (inclui GLUTEO_MAXIMO/MEDIO, CARDIO, ALONGAMENTO). */
export const SPLIT_MUSCLE_GROUPS = [
  "PEITO",
  "COSTAS",
  "OMBROS",
  "BICEPS",
  "TRICEPS",
  "ANTEBRACO",
  "QUADRICEPS",
  "POSTERIOR_DE_COXA",
  "GLUTEOS",
  "GLUTEO_MAXIMO",
  "GLUTEO_MEDIO",
  "ADUTORES",
  "ABDUTORES",
  "PANTURRILHA",
  "ABDOMEN",
  "LOMBAR",
  "TRAPECIO",
  "CARDIO",
  "ALONGAMENTO",
] as const;

export type SplitMuscleGroup = (typeof SPLIT_MUSCLE_GROUPS)[number];

export type Microcycle = {
  weekNumber: number;
  type: MicrocycleType;
  notes: string | null;
};

export type WeeklySplit = {
  dayOfWeek: number;
  label: string | null;
  muscleGroups: SplitMuscleGroup[];
  restDay: boolean;
};

/**
 * T-120 (issue #262): Técnicas avançadas de prescrição e blocos não-resistidos (CARDIO / STRETCHING).
 */
export const TRAINING_TECHNIQUES = [
  "STRAIGHT_SET",
  "DROP_SET",
  "BI_SET",
  "TRI_SET",
  "SUPER_SET",
  "REST_PAUSE",
  "MYO_REPS",
  "CLUSTER_SET",
  "FST7",
  "PYRAMID",
] as const;

export type TrainingTechnique = (typeof TRAINING_TECHNIQUES)[number];

export type NonResistanceBlockType = "CARDIO" | "STRETCHING";

export type ActivityBlock = {
  id: string;
  type: NonResistanceBlockType;
  description: string;
  durationSeconds: number;
  met: number | null;
  orderIndex: number;
};

export type AddActivityBlockPayload = {
  type: NonResistanceBlockType;
  description: string;
  durationMinutes: number;
  met: number | null;
  orderIndex?: number;
};

const INTENSITY_LABEL: Record<IntensityType, string> = {
  RPE: "RPE",
  RIR: "RIR",
  PERCENT_1RM: "%1RM",
  ABSOLUTE_LOAD: "Carga absoluta",
};

/**
 * Formata a intensidade prescrita (tipo + valor opcional) para exibição ao atleta.
 * Retorna `null` quando `intensityType` não estiver definido.
 */
export function formatIntensityLabel(
  intensityType?: IntensityType | null,
  intensityValue?: number | null
): string | null {
  if (!intensityType) return null;
  const label = INTENSITY_LABEL[intensityType] ?? intensityType;
  if (
    intensityValue === null ||
    intensityValue === undefined ||
    Number.isNaN(intensityValue)
  ) {
    return label;
  }
  if (intensityType === "PERCENT_1RM") {
    return `${label} ${intensityValue}%`;
  }
  if (intensityType === "ABSOLUTE_LOAD") {
    return `${label} ${intensityValue} kg`;
  }
  return `${label} ${intensityValue}`;
}

export type ExerciseReference = {
  authors: string;
  title: string;
  source: string;
  year: number | null;
};

export type Exercise = {
  id: string;
  name: string;
  muscleGroups: MuscleGroup[];
  equipment: string;
  execution: string;
  commonErrors: string[];
  progressions: string[];
  regressions: string[];
  contraindications: string[];
  references: ExerciseReference[];
  version: number;
  superseded: boolean;
};

export type Periodization = {
  id: string;
  athleteId: string;
  name: string;
  description: string | null;
  startDate: string | null;
  endDate: string | null;
  status: string;
  totalWeeks?: number;
  microcycles?: Microcycle[];
  weeklySplits?: WeeklySplit[];
  deleted: boolean;
};

export type TrainingPlan = {
  id: string;
  athleteId: string;
  periodizationId: string;
  name: string;
  description: string | null;
  version: number;
  previousVersionId: string | null;
  status: TrainingStatus;
  createdAt: string;
  updatedAt: string;
  deleted: boolean;
};

export type ExercisePrescription = {
  id: string;
  exerciseId: string | null;
  exerciseName: string;
  customExercise: boolean;
  orderIndex: number;
  sets: number;
  repetitions: number;
  repsMin?: number | null;
  repsMax?: number | null;
  tempo?: string | null;
  technique?: TrainingTechnique | null;
  load: number | null;
  intensityType: IntensityType;
  intensityValue: number | null;
  restSeconds: number;
  notes: string | null;
  exerciseVersion: number | null;
  newerVersionAvailable: boolean;
  currentExerciseId: string | null;
};

export type TrainingSession = {
  id: string;
  periodizationId: string;
  planId: string | null;
  athleteId: string;
  name: string;
  description: string | null;
  weekNumber: number;
  dayOfWeek: number;
  status: TrainingStatus;
  exercises: ExercisePrescription[];
  activityBlocks?: ActivityBlock[];
  deleted: boolean;
};

type CreatePeriodizationPayload = {
  athleteId: string;
  name: string;
  description: string;
  startDate: string;
  endDate: string;
};

type CreatePlanPayload = {
  athleteId: string;
  periodizationId: string;
  name: string;
  description: string;
};

type CreateSessionPayload = {
  athleteId: string;
  periodizationId: string;
  planId: string;
  name: string;
  description: string;
  weekNumber: number;
  dayOfWeek: number;
};

export type AddExercisePayload = {
  exerciseId: string;
  exerciseName: string;
  orderIndex: number;
  sets: number;
  repetitions: number;
  repsMin?: number | null;
  repsMax?: number | null;
  tempo?: string | null;
  technique?: TrainingTechnique | null;
  load: number | null;
  intensityType: IntensityType;
  intensityValue: number | null;
  restSeconds: number;
};

/** Corpo do PUT /trainings/{id}/exercises/{prescriptionId} (T-068/T-073/T-120). */
export type UpdateExercisePrescriptionPayload = {
  exerciseId: string | null;
  exerciseName: string;
  sets: number;
  repetitions: number;
  repsMin?: number | null;
  repsMax?: number | null;
  tempo?: string | null;
  technique?: TrainingTechnique | null;
  load: number | null;
  intensityType: IntensityType;
  /** Contrato T-113 (#255): opcional (null permitido) e aceita 0 para RIR. */
  intensityValue: number | null;
  restSeconds: number;
  notes: string | null;
};

/**
 * Converte a prescrição atual no corpo de edição. Quando `currentExercise` é
 * informado, a prescrição passa a apontar para a versão corrente da biblioteca
 * (T-069) preservando séries, repetições, carga, intensidade e descanso.
 */
export function prescriptionUpdatePayload(
  prescription: ExercisePrescription,
  currentExercise?: Pick<Exercise, "id" | "name">
): UpdateExercisePrescriptionPayload {
  if (prescription.intensityValue === null) {
    throw new Error(
      "Preencha o valor da intensidade antes de trocar a versão do exercício."
    );
  }
  return {
    exerciseId: currentExercise?.id ?? prescription.exerciseId,
    exerciseName: currentExercise?.name ?? prescription.exerciseName,
    sets: prescription.sets,
    repetitions: prescription.repetitions,
    repsMin: prescription.repsMin ?? null,
    repsMax: prescription.repsMax ?? null,
    tempo: prescription.tempo ?? null,
    technique: prescription.technique ?? null,
    load: prescription.load,
    intensityType: prescription.intensityType,
    intensityValue: prescription.intensityValue,
    restSeconds: prescription.restSeconds,
    notes: prescription.notes,
  };
}

/** Formata repetições exibindo faixa (ex.: "12–15") quando repsMin/repsMax estão definidos. */
export function formatRepsLabel(item: {
  repetitions: number;
  repsMin?: number | null;
  repsMax?: number | null;
}): string {
  if (
    item.repsMin != null &&
    item.repsMax != null &&
    item.repsMin > 0 &&
    item.repsMax >= item.repsMin &&
    item.repsMax !== item.repsMin
  ) {
    return `${item.repsMin}–${item.repsMax}`;
  }
  if (item.repsMin != null && item.repsMin > 0 && item.repsMax == null) {
    return `${item.repsMin}+`;
  }
  return String(item.repetitions);
}

export type VolumeZone = "LOW" | "TARGET" | "HIGH";

export type WeeklyMuscleVolumeItem = {
  muscleGroup: MuscleGroup;
  effectiveSets: number;
  zone: VolumeZone;
};

/**
 * T-121 — Calcula séries efetivas semanais por grupo muscular com faixas de referência
 * (Baixo < 10, Alvo 10–20, Alto > 20 séries/semana).
 */
export function computeWeeklyMuscleVolume(
  sessions: TrainingSession[],
  exercises: Exercise[],
  weekNumber: number
): WeeklyMuscleVolumeItem[] {
  const byId = new Map(exercises.map((exercise) => [exercise.id, exercise]));
  const counts = new Map<MuscleGroup, number>();

  for (const session of sessions) {
    if (session.weekNumber !== weekNumber || session.deleted) continue;
    for (const prescription of session.exercises) {
      if (!prescription.exerciseId) continue;
      const lib = byId.get(prescription.exerciseId);
      if (!lib) continue;
      for (const group of lib.muscleGroups) {
        counts.set(group, (counts.get(group) ?? 0) + prescription.sets);
      }
    }
  }

  return Array.from(counts.entries())
    .map(([muscleGroup, effectiveSets]) => ({
      muscleGroup,
      effectiveSets,
      zone: (effectiveSets < 10 ? "LOW" : effectiveSets <= 20 ? "TARGET" : "HIGH") as VolumeZone,
    }))
    .sort((a, b) => b.effectiveSets - a.effectiveSets);
}

/** T-074 — versões visíveis do plano, da mais recente para a mais antiga. */
export function sortPlanVersions(plans: TrainingPlan[]): TrainingPlan[] {
  return plans
    .filter((plan) => !plan.deleted)
    .slice()
    .sort(
      (a, b) =>
        b.version - a.version ||
        new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime()
    );
}

/**
 * T-074 — versão corrente para o atleta: a ACTIVE mais recente liberada pelo
 * coach. Rascunhos e versões em revisão nunca aparecem para o atleta (o
 * backend já filtra, mas repetimos a regra para manter a UI previsível).
 */
export function currentPlanVersion(plans: TrainingPlan[]): TrainingPlan | undefined {
  return sortPlanVersions(plans).find((plan) => plan.status === "ACTIVE");
}

/**
 * T-074 — histórico de versões anteriores à corrente. Inclui versões ACTIVE
 * antigas (quando o coach publicou uma nova sem finalizar a anterior) e
 * FINISHED, sempre da mais recente para a mais antiga.
 */
export function previousPlanVersions(
  plans: TrainingPlan[],
  current?: TrainingPlan
): TrainingPlan[] {
  const sorted = sortPlanVersions(plans);
  if (!current) return sorted;
  return sorted.filter(
    (plan) => plan.id !== current.id && plan.version < current.version
  );
}

export type PlanContentChange = "ADDED" | "REMOVED" | "CHANGED" | "UNCHANGED";

export type PrescriptionComparison = {
  exerciseName: string;
  change: PlanContentChange;
  previousSummary: string | null;
  currentSummary: string | null;
};

export type SessionComparison = {
  key: string;
  name: string;
  weekNumber: number;
  dayOfWeek: number;
  change: PlanContentChange;
  previous: TrainingSession | null;
  current: TrainingSession | null;
  exerciseChanges: PrescriptionComparison[];
};

export type PlanComparison = {
  previous: TrainingPlan;
  current: TrainingPlan;
  sessions: SessionComparison[];
  summary: {
    added: number;
    removed: number;
    changed: number;
    unchanged: number;
    previousExerciseCount: number;
    currentExerciseCount: number;
  };
};

function prescriptionSummary(prescription: ExercisePrescription): string {
  const intensity =
    prescription.intensityValue !== null
      ? ` · ${prescription.intensityType} ${prescription.intensityValue}`
      : ` · ${prescription.intensityType}`;
  return (
    `${prescription.sets}×${prescription.repetitions} · ${prescription.load} kg` +
    `${intensity} · descanso ${prescription.restSeconds}s` +
    (prescription.notes ? ` · ${prescription.notes}` : "")
  );
}

function compareExercises(
  previous: TrainingSession | null,
  current: TrainingSession | null
): PrescriptionComparison[] {
  const previousOrdered = (previous?.exercises ?? [])
    .slice()
    .sort((a, b) => a.orderIndex - b.orderIndex);
  const currentOrdered = (current?.exercises ?? [])
    .slice()
    .sort((a, b) => a.orderIndex - b.orderIndex);
  const length = Math.max(previousOrdered.length, currentOrdered.length);
  const changes: PrescriptionComparison[] = [];

  for (let index = 0; index < length; index += 1) {
    const before = previousOrdered[index];
    const after = currentOrdered[index];
    const beforeSummary = before ? prescriptionSummary(before) : null;
    const afterSummary = after ? prescriptionSummary(after) : null;
    let change: PlanContentChange = "UNCHANGED";
    if (!before) change = "ADDED";
    else if (!after) change = "REMOVED";
    else if (
      before.exerciseName !== after.exerciseName ||
      beforeSummary !== afterSummary
    ) {
      change = "CHANGED";
    }
    changes.push({
      exerciseName: after?.exerciseName ?? before?.exerciseName ?? "Exercício",
      change,
      previousSummary: beforeSummary,
      currentSummary: afterSummary,
    });
  }

  return changes;
}

function sessionComparisonKey(
  session: TrainingSession,
  seen: Map<string, number>
): string {
  const base = `${session.weekNumber}|${session.dayOfWeek}|${session.name
    .trim()
    .toLowerCase()}`;
  const occurrence = seen.get(base) ?? 0;
  seen.set(base, occurrence + 1);
  return occurrence === 0 ? base : `${base}#${occurrence}`;
}

/**
 * T-074 — compara a versão anterior com a corrente. Sessões são identificadas
 * por semana + dia + nome (a cópia da nova versão preserva esses campos) e os
 * exercícios por posição, para destacar inclusões, remoções e edições.
 */
export function comparePlanVersions(
  previous: TrainingPlan,
  current: TrainingPlan,
  previousSessions: TrainingSession[],
  currentSessions: TrainingSession[]
): PlanComparison {
  const seen = new Map<string, number>();
  const previousByKey = new Map<string, TrainingSession>();
  const currentByKey = new Map<string, TrainingSession>();

  previousSessions
    .filter((session) => !session.deleted)
    .forEach((session) =>
      previousByKey.set(sessionComparisonKey(session, seen), session)
    );
  seen.clear();
  currentSessions
    .filter((session) => !session.deleted)
    .forEach((session) =>
      currentByKey.set(sessionComparisonKey(session, seen), session)
    );

  const keys = new Set([...currentByKey.keys(), ...previousByKey.keys()]);
  const sessions: SessionComparison[] = [...keys].map((key) => {
    const before = previousByKey.get(key) ?? null;
    const after = currentByKey.get(key) ?? null;
    const exerciseChanges = compareExercises(before, after);
    let change: PlanContentChange = "UNCHANGED";
    if (!before) change = "ADDED";
    else if (!after) change = "REMOVED";
    else if (exerciseChanges.some((item) => item.change !== "UNCHANGED"))
      change = "CHANGED";
    const reference = after ?? before;
    return {
      key,
      name: reference?.name ?? "Sessão",
      weekNumber: reference?.weekNumber ?? 0,
      dayOfWeek: reference?.dayOfWeek ?? 0,
      change,
      previous: before,
      current: after,
      exerciseChanges,
    };
  });

  sessions.sort(
    (a, b) =>
      a.weekNumber - b.weekNumber ||
      a.dayOfWeek - b.dayOfWeek ||
      a.name.localeCompare(b.name)
  );

  return {
    previous,
    current,
    sessions,
    summary: {
      added: sessions.filter((session) => session.change === "ADDED").length,
      removed: sessions.filter((session) => session.change === "REMOVED").length,
      changed: sessions.filter((session) => session.change === "CHANGED").length,
      unchanged: sessions.filter((session) => session.change === "UNCHANGED")
        .length,
      previousExerciseCount: previousSessions
        .filter((session) => !session.deleted)
        .reduce((total, session) => total + session.exercises.length, 0),
      currentExerciseCount: currentSessions
        .filter((session) => !session.deleted)
        .reduce((total, session) => total + session.exercises.length, 0),
    },
  };
}

const keys = {
  periodizations: (athleteId: string) => ["training", "periodizations", athleteId],
  plans: (athleteId: string) => ["training", "plans", athleteId],
  sessions: (periodizationId: string) => ["training", "sessions", periodizationId],
  athleteSessions: (athleteId: string, planId: string) =>
    ["training", "athlete-sessions", athleteId, planId],
  exercises: (name: string, muscleGroup: MuscleGroup | "") =>
    ["training", "exercises", name, muscleGroup],
};

function rootRequestConfig() {
  return { baseURL: apiRootBaseURL };
}

async function listExercises(
  name: string,
  muscleGroup: MuscleGroup | "",
  signal?: AbortSignal
): Promise<Exercise[]> {
  const { data } = await apiClient.get<Exercise[]>("/api/library/exercises", {
    ...rootRequestConfig(),
    params: { name: name || undefined, muscleGroup: muscleGroup || undefined },
    signal,
  });
  return data.filter((exercise) => !exercise.superseded);
}

async function listPeriodizations(athleteId: string): Promise<Periodization[]> {
  const { data } = await apiClient.get<Periodization[]>(
    `/api/training/periodizations/athlete/${athleteId}`,
    rootRequestConfig()
  );
  return data.filter((periodization) => !periodization.deleted);
}

async function listPlans(athleteId: string): Promise<TrainingPlan[]> {
  const { data } = await apiClient.get<TrainingPlan[]>(
    `/api/training/plans/athlete/${athleteId}`,
    rootRequestConfig()
  );
  return data.filter((plan) => !plan.deleted);
}

async function listSessions(periodizationId: string): Promise<TrainingSession[]> {
  const { data } = await apiClient.get<TrainingSession[]>(
    `/api/training/trainings/periodization/${periodizationId}`,
    rootRequestConfig()
  );
  return data.filter((session) => !session.deleted);
}

async function listAthleteSessions(
  athleteId: string,
  planId: string
): Promise<TrainingSession[]> {
  const { data } = await apiClient.get<TrainingSession[]>(
    `/api/training/trainings/athlete/${athleteId}`,
    { ...rootRequestConfig(), params: { planId } }
  );
  return data.filter((session) => !session.deleted);
}

export type SaveExercisePayload = {
  name: string;
  muscleGroups: MuscleGroup[];
  equipment: EquipmentType | string;
  execution: string;
  commonErrors?: string[];
  progressions?: string[];
  regressions?: string[];
  contraindications?: string[];
  references?: ExerciseReference[];
};

export function useCreateExercise() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (payload: SaveExercisePayload) => {
      const { data } = await apiClient.post<Exercise>(
        "/api/library/exercises",
        payload,
        { baseURL: apiRootBaseURL }
      );
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["training", "exercises"] });
    },
  });
}

export function useUpdateExercise() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({
      id,
      payload,
    }: {
      id: string;
      payload: SaveExercisePayload;
    }) => {
      const { data } = await apiClient.put<Exercise>(
        `/api/library/exercises/${id}`,
        payload,
        { baseURL: apiRootBaseURL }
      );
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["library", "exercises"] });
      queryClient.invalidateQueries({ queryKey: ["training"] });
    },
  });
}

export function useExercises(
  name: string,
  muscleGroup: MuscleGroup | "",
  enabled = true
) {
  return useQuery({
    queryKey: keys.exercises(name, muscleGroup),
    queryFn: ({ signal }) => listExercises(name, muscleGroup, signal),
    enabled,
  });
}

export function usePeriodizations(athleteId: string) {
  return useQuery({
    queryKey: keys.periodizations(athleteId),
    queryFn: () => listPeriodizations(athleteId),
    enabled: Boolean(athleteId),
  });
}

export function useTrainingPlans(athleteId: string) {
  return useQuery({
    queryKey: keys.plans(athleteId),
    queryFn: () => listPlans(athleteId),
    enabled: Boolean(athleteId),
  });
}

export function useTrainingSessions(periodizationId: string) {
  return useQuery({
    queryKey: keys.sessions(periodizationId),
    queryFn: () => listSessions(periodizationId),
    enabled: Boolean(periodizationId),
  });
}

export function useAthleteTrainingSessions(athleteId: string, planId: string) {
  return useQuery({
    queryKey: keys.athleteSessions(athleteId, planId),
    queryFn: () => listAthleteSessions(athleteId, planId),
    enabled: Boolean(athleteId && planId),
  });
}

export function useCreatePeriodization(athleteId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (payload: Omit<CreatePeriodizationPayload, "athleteId">) => {
      const { data } = await apiClient.post<Periodization>(
        "/api/training/periodizations",
        { ...payload, athleteId },
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.periodizations(athleteId) }),
  });
}

export function useCreateTrainingPlan(athleteId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (payload: Omit<CreatePlanPayload, "athleteId">) => {
      const { data } = await apiClient.post<TrainingPlan>(
        "/api/training/plans",
        { ...payload, athleteId },
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.plans(athleteId) }),
  });
}

export function useCreateTrainingSession(athleteId: string, periodizationId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (payload: Omit<CreateSessionPayload, "athleteId" | "periodizationId">) => {
      const { data } = await apiClient.post<TrainingSession>(
        "/api/training/trainings",
        { ...payload, athleteId, periodizationId },
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

export function useAddExerciseToSession(periodizationId: string, sessionId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (payload: AddExercisePayload) => {
      const { data } = await apiClient.post<TrainingSession>(
        `/api/training/trainings/${sessionId}/exercises`,
        {
          ...payload,
          customExercise: false,
          notes: null,
        },
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

export function useReorderSessionExercises(periodizationId: string, sessionId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (orderedPrescriptionIds: string[]) => {
      const { data } = await apiClient.put<TrainingSession>(
        `/api/training/trainings/${sessionId}/exercises/reorder`,
        { orderedPrescriptionIds },
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

async function updatePrescription(
  sessionId: string,
  prescriptionId: string,
  payload: UpdateExercisePrescriptionPayload
): Promise<TrainingSession> {
  const { data } = await apiClient.put<TrainingSession>(
    `/api/training/trainings/${sessionId}/exercises/${prescriptionId}`,
    payload,
    rootRequestConfig()
  );
  return data;
}

async function removePrescription(
  sessionId: string,
  prescriptionId: string
): Promise<TrainingSession> {
  const { data } = await apiClient.delete<TrainingSession>(
    `/api/training/trainings/${sessionId}/exercises/${prescriptionId}`,
    rootRequestConfig()
  );
  return data;
}

function invalidateSessionCaches(
  queryClient: QueryClient,
  periodizationId: string
) {
  queryClient.invalidateQueries({ queryKey: keys.sessions(periodizationId) });
  queryClient.invalidateQueries({ queryKey: ["training", "athlete-sessions"] });
  queryClient.invalidateQueries({ queryKey: ["diets", "energy-balance"] });
}

/** T-073 — edita uma prescrição já criada, inclusive em treino ativo. */
export function useUpdateExercisePrescription(
  periodizationId: string,
  sessionId: string
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      prescriptionId,
      payload,
    }: {
      prescriptionId: string;
      payload: UpdateExercisePrescriptionPayload;
    }) => updatePrescription(sessionId, prescriptionId, payload),
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

/** T-073 — remove uma prescrição do treino (inclusive ativo). */
export function useRemoveExercisePrescription(
  periodizationId: string,
  sessionId: string
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (prescriptionId: string) =>
      removePrescription(sessionId, prescriptionId),
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

/**
 * T-073 — troca a prescrição pela versão corrente do exercício da biblioteca.
 * Busca o exercício corrente (T-069) e reenvia a prescrição com o novo
 * `exerciseId`/nome, mantendo os demais parâmetros.
 */
export function useApplyCurrentExerciseVersion(
  periodizationId: string,
  sessionId: string
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (prescription: ExercisePrescription) => {
      if (!prescription.currentExerciseId) {
        throw new Error("Este exercício não tem uma versão mais nova.");
      }
      const { data: currentExercise } = await apiClient.get<Exercise>(
        `/api/library/exercises/${prescription.currentExerciseId}`,
        rootRequestConfig()
      );
      return updatePrescription(
        sessionId,
        prescription.id,
        prescriptionUpdatePayload(prescription, currentExercise)
      );
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

/**
 * T-074 / Issue #43 — cria a nova versão do plano. Por padrão duplica as sessões da versão
 * de origem ou permite começar em branco (copySessions: false). A nova versão nasce em DRAFT
 * e mantém previousVersionId apontando para a origem (histórico encadeado imutável).
 */
export function useCreateTrainingPlanVersion(
  athleteId: string,
  periodizationId: string
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({
      planId,
      newName,
      newDescription,
      copySessions = true,
    }: {
      planId: string;
      newName: string;
      newDescription: string;
      copySessions?: boolean;
    }) => {
      const { data } = await apiClient.post<TrainingPlan>(
        `/api/training/plans/${planId}/versions`,
        { newName, newDescription, copySessions },
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: keys.plans(athleteId) });
      queryClient.invalidateQueries({ queryKey: keys.sessions(periodizationId) });
      queryClient.invalidateQueries({
        queryKey: ["training", "athlete-sessions"],
      });
    },
  });
}

export function useTransitionTrainingPlan(athleteId: string, periodizationId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ planId, targetStatus }: { planId: string; targetStatus: TrainingStatus }) => {
      const { data } = await apiClient.post<TrainingPlan>(
        `/api/training/plans/${planId}/transition`,
        { targetStatus },
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: keys.plans(athleteId) });
      invalidateSessionCaches(queryClient, periodizationId);
    },
  });
}

export function useTransitionTrainingSession(
  periodizationId: string,
  sessionId: string
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (targetStatus: TrainingStatus) => {
      const { data } = await apiClient.post<TrainingSession>(
        `/api/training/trainings/${sessionId}/transition`,
        { targetStatus },
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

/** T-119 — Atualiza esquema semanal (microciclos + weeklySplits) da periodização. */
export function useUpdatePeriodizationSchedule(athleteId: string, periodizationId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (payload: {
      microcycles: Microcycle[] | null;
      weeklySplits: WeeklySplit[] | null;
    }) => {
      const { data } = await apiClient.put<Periodization>(
        `/api/training/periodizations/${periodizationId}/schedule`,
        payload,
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: keys.periodizations(athleteId) });
    },
  });
}

/** T-119 — Gera semanas de treino a partir das sessões-template do plano (idempotente). */
export function useGenerateWeeklyTrainings(
  athleteId: string,
  periodizationId: string,
  planId: string
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (payload?: { fromWeek?: number; toWeek?: number }) => {
      const { data } = await apiClient.post<TrainingSession[]>(
        `/api/training/plans/${planId}/generate-weeks`,
        payload ?? {},
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => {
      invalidateSessionCaches(queryClient, periodizationId);
      queryClient.invalidateQueries({ queryKey: keys.plans(athleteId) });
    },
  });
}

/** T-120 (#262) — Adiciona um bloco não-resistido (CARDIO / STRETCHING) à sessão. */
export function useAddActivityBlock(periodizationId: string, sessionId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (payload: AddActivityBlockPayload) => {
      const { data } = await apiClient.post<TrainingSession>(
        `/api/training/trainings/${sessionId}/activity-blocks`,
        payload,
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

/** T-120 (#262) — Remove um bloco não-resistido (CARDIO / STRETCHING) da sessão. */
export function useRemoveActivityBlock(periodizationId: string, sessionId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (blockId: string) => {
      const { data } = await apiClient.delete<TrainingSession>(
        `/api/training/trainings/${sessionId}/activity-blocks/${blockId}`,
        rootRequestConfig()
      );
      return data;
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

/** T-121 — Replica todas as sessões de uma semana de origem para uma semana de destino. */
export function useReplicateWeekSessions(
  athleteId: string,
  periodizationId: string,
  planId: string
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({
      sourceSessions,
      targetWeek,
    }: {
      sourceSessions: TrainingSession[];
      targetWeek: number;
    }) => {
      const created: TrainingSession[] = [];
      for (const source of sourceSessions) {
        const { data: session } = await apiClient.post<TrainingSession>(
          "/api/training/trainings",
          {
            athleteId,
            periodizationId,
            planId,
            name: source.name,
            description: source.description ?? "",
            weekNumber: targetWeek,
            dayOfWeek: source.dayOfWeek,
          },
          rootRequestConfig()
        );
        for (const ex of source.exercises) {
          if (!ex.exerciseId) continue;
          await apiClient.post<TrainingSession>(
            `/api/training/trainings/${session.id}/exercises`,
            {
              exerciseId: ex.exerciseId,
              exerciseName: ex.exerciseName,
              orderIndex: ex.orderIndex,
              sets: ex.sets,
              repetitions: ex.repetitions,
              repsMin: ex.repsMin ?? null,
              repsMax: ex.repsMax ?? null,
              tempo: ex.tempo ?? null,
              technique: ex.technique ?? null,
              load: ex.load,
              intensityType: ex.intensityType,
              intensityValue: ex.intensityValue,
              restSeconds: ex.restSeconds,
              customExercise: ex.customExercise,
              notes: ex.notes ?? null,
            },
            rootRequestConfig()
          );
        }
        for (const block of source.activityBlocks ?? []) {
          await apiClient.post<TrainingSession>(
            `/api/training/trainings/${session.id}/activity-blocks`,
            {
              type: block.type,
              description: block.description,
              durationSeconds: block.durationSeconds,
              met: block.met,
              orderIndex: block.orderIndex,
            },
            rootRequestConfig()
          );
        }
        created.push(session);
      }
      return created;
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}

/** T-121 — Edição em lote de séries e faixa de repetições para sessões selecionadas. */
export function useBulkUpdateSessionPrescriptions(periodizationId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({
      sessions,
      sets,
      repsMin,
      repsMax,
    }: {
      sessions: TrainingSession[];
      sets?: number | null;
      repsMin?: number | null;
      repsMax?: number | null;
    }) => {
      for (const session of sessions) {
        if (session.status === "FINISHED") continue;
        for (const ex of session.exercises) {
          await updatePrescription(session.id, ex.id, {
            exerciseId: ex.exerciseId,
            exerciseName: ex.exerciseName,
            sets: sets != null && sets > 0 ? sets : ex.sets,
            repetitions: repsMax != null && repsMax > 0 ? repsMax : ex.repetitions,
            repsMin: repsMin !== undefined ? repsMin : (ex.repsMin ?? null),
            repsMax: repsMax !== undefined ? repsMax : (ex.repsMax ?? null),
            tempo: ex.tempo ?? null,
            technique: ex.technique ?? null,
            load: ex.load,
            intensityType: ex.intensityType,
            intensityValue: ex.intensityValue,
            restSeconds: ex.restSeconds,
            notes: ex.notes,
          });
        }
      }
    },
    onSuccess: () => invalidateSessionCaches(queryClient, periodizationId),
  });
}
