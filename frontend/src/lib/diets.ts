import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiClient } from "./api-client";
import { getCurrentUserId } from "./auth";

/**
 * E3 — Dietas versionadas (US-011, US-014, US-015, US-016, US-017).
 *
 * Contrato alinhado ao backend (DietController, /api/v1/diets): a criação
 * recebe athleteId no corpo, a listagem usa /diets/history?athleteId= e a
 * resposta traz os macros planos (calories/protein/...). Este módulo traduz
 * para o formato da UI (`macros` aninhado) nas bordas.
 * Os nomes de campos espelham o agregado de domínio
 * (com.fitness.procoach.nutrition: Diet + Macronutrients, T-050) e as regras
 * que ele impõe:
 *
 * - nunca sobrescrever (US-015 / regra inegociável 3): este módulo só expõe
 *   criação da v1 e criação de nova versão a partir de uma versão existente;
 *   não existe PUT/PATCH/DELETE aqui. No domínio, criar nova versão congela
 *   a anterior (readOnly) e exige changeReason;
 * - fluxo de status travado (US-017): DRAFT -> IN_REVIEW -> APPROVED ->
 *   ARCHIVED (terminal). DIET_STATUS_FLOW espelha a máquina de estados do
 *   domínio — a UI só oferece a transição seguinte e bloqueia as demais;
 * - auditoria (US-016): cada versão traz quem criou (createdBy), quando
 *   (createdAt) e o motivo (changeReason). createdBy/updatedBy são UUIDs de
 *   usuário: o núcleo não expõe nomes — a tela exibe o ID (mono).
 *
 * O domínio guarda apenas os totais de macronutrientes — sem refeições ou
 * alimentos por enquanto.
 */

export const DIET_OBJECTIVES = [
  "CUTTING",
  "HYPERTROPHY",
  "MAINTENANCE",
  "BULKING",
  "WEIGHT_LOSS",
] as const;

export type DietObjective = (typeof DIET_OBJECTIVES)[number];

export type DietStatus = "DRAFT" | "IN_REVIEW" | "APPROVED" | "ARCHIVED";

export type Macronutrients = {
  calories: number; // kcal
  protein: number; // g
  carbohydrates: number; // g
  fat: number; // g
};

export type FoodSource = "TACO" | "CUSTOM" | "USDA";
export type FoodKind = "FOOD" | "SUPPLEMENT_CALORIC";
export type FoodState = "RAW" | "AS_SERVED";

export const QUANTITY_UNITS = [
  "GRAM",
  "ML",
  "UNIT",
  "TABLESPOON",
  "TEASPOON",
  "CUP",
  "SLICE",
  "SCOOP",
] as const;

export type QuantityUnit = (typeof QUANTITY_UNITS)[number];

export const QUANTITY_UNIT_LABEL: Record<QuantityUnit, string> = {
  GRAM: "g",
  ML: "ml",
  UNIT: "unidade(s)",
  TABLESPOON: "colher(es) de sopa",
  TEASPOON: "colher(es) de chá",
  CUP: "xícara(s)",
  SLICE: "fatia(s)",
  SCOOP: "scoop(s)",
};

export const DEFAULT_UNIT_GRAMS: Partial<Record<QuantityUnit, number>> = {
  GRAM: 1,
  ML: 1,
  TABLESPOON: 15,
  TEASPOON: 5,
  CUP: 240,
};

export function resolveUnitGrams(
  unit: QuantityUnit,
  householdMeasureGrams?: number | null
): number | null {
  const defaultFactor = DEFAULT_UNIT_GRAMS[unit];
  if (defaultFactor != null) return defaultFactor;
  if (householdMeasureGrams != null && householdMeasureGrams > 0) {
    return householdMeasureGrams;
  }
  return null;
}

export function convertQuantityToGrams(
  unit: QuantityUnit,
  value: number,
  householdMeasureGrams?: number | null
): number | null {
  if (!Number.isFinite(value) || value <= 0) return null;
  const factor = resolveUnitGrams(unit, householdMeasureGrams);
  return factor != null ? Number((value * factor).toFixed(1)) : null;
}

export type MealTarget = {
  calories: number;
  protein: number;
  carbohydrates: number;
  fat: number;
};

export type MealItem = {
  id: string;
  foodId: string | null;
  name: string;
  source: FoodSource;
  kind: FoodKind;
  state: FoodState;
  quantityG: number;
  quantityUnit?: QuantityUnit;
  quantityValue?: number;
  householdMeasure: string | null;
  preparation: string | null;
  foodGroup?: string | null;
  estimatedCookedWeightG?: number | null;
  calories: number;
  protein: number;
  carbohydrates: number;
  fat: number;
};

export type Meal = {
  id: string;
  name: string;
  order: number;
  time: string | null;
  notes: string | null;
  target: MealTarget | null;
  items: MealItem[];
  totals: Macronutrients | null;
};

export type DietWarningCode =
  | "ZERO_CARBOHYDRATE"
  | "ZERO_FAT"
  | "ZERO_PROTEIN"
  | "MACRO_CALORIE_MISMATCH"
  | "LOW_CALORIES_VS_TMB"
  | "AGGRESSIVE_DEFICIT"
  | "PROTEIN_BELOW_RANGE"
  | "FAT_BELOW_RANGE"
  | "FIBER_BELOW_RECOMMENDATION"
  | "RESTRICTION_CONFLICT"
  | "RAW_WEIGHT_ASSUMED"
  | "SUPPLEMENT_EXCLUDED_FROM_MACROS";

export type DietWarningSeverity = "INFO" | "WARNING" | "CRITICAL";

export type DietWarning = {
  code: DietWarningCode;
  severity: DietWarningSeverity;
  message: string;
};

// Uma linha = uma versão da dieta (v1, v2, ...). No domínio cada versão é
// uma instância do agregado Diet encadeada por previousVersionId.
export type DietVersion = {
  id: string;
  coachId: string; // UUID do coach (tenant) — espelho de CoachId
  athleteId: string; // UUID do atleta — espelho de AthleteId
  objective: DietObjective;
  macros: Macronutrients;
  targets?: Macronutrients;
  meals: Meal[];
  totals: Macronutrients;
  warnings: DietWarning[];
  status: DietStatus;
  version: number; // v1 = 1
  previousVersionId: string | null; // null na v1
  changeReason: string | null; // motivo da alteração (auditoria, US-016); null na v1
  createdBy: string; // UUID de quem criou ESTA versão
  createdByName?: string | null; // Nome amigável quando exposto pelo backend
  updatedBy: string; // UUID do último usuário que tocou o registro
  updatedByName?: string | null; // Nome amigável quando exposto pelo backend
  createdAt: string; // ISO-8601 (Instant do domínio)
  updatedAt: string; // ISO-8601 (Instant do domínio)
  readOnly: boolean; // versão anterior já congelada — imutável
  deleted: boolean; // soft-delete (regra inegociável 5) — nunca renderizar
};

export type CreateDietPayload = {
  objective: DietObjective;
  macros: Macronutrients;
};

export type CreateDietVersionPayload = CreateDietPayload & {
  changeReason: string; // obrigatório no domínio (auditoria, US-016)
};

export type ChangeDietStatusPayload = {
  status: DietStatus;
};

export type AddMealPayload = {
  name: string;
  order: number;
  time?: string | null;
  notes?: string | null;
  target?: MealTarget | null;
};

export type AddMealItemPayload = {
  foodId?: string | null;
  name: string;
  source: FoodSource;
  kind: FoodKind;
  state: FoodState;
  quantityG?: number;
  quantityUnit?: QuantityUnit;
  quantityValue?: number;
  householdMeasure?: string | null;
  preparation?: string | null;
  foodGroup?: string | null;
  estimatedCookedWeightG?: number | null;
  calories: number;
  protein: number;
  carbohydrates: number;
  fat: number;
};

export type DuplicateMealPayload = {
  name?: string | null;
  time?: string | null;
  order?: number | null;
};

/**
 * Suposição de contrato (T-112 / #254): edição de item de refeição em rascunho.
 * PUT /api/v1/diets/{dietId}/meals/{mealId}/items/{itemId}
 */
export type UpdateMealItemPayload = {
  quantityG: number;
  householdMeasure?: string | null;
  preparation?: string | null;
  calories: number;
  protein: number;
  carbohydrates: number;
  fat: number;
};

// Espelho client-side da máquina de estados do domínio (US-017, critério 2:
// transições inválidas bloqueadas). Sempre oferecer no máximo a PRÓXIMA
// transição; ARCHIVED é terminal.
export const DIET_STATUS_FLOW: Record<DietStatus, DietStatus | null> = {
  DRAFT: "IN_REVIEW",
  IN_REVIEW: "APPROVED",
  APPROVED: "ARCHIVED",
  ARCHIVED: null,
};

export const OBJECTIVE_LABEL: Record<DietObjective, string> = {
  CUTTING: "Cutting",
  HYPERTROPHY: "Hipertrofia",
  MAINTENANCE: "Manutenção",
  BULKING: "Bulking",
  WEIGHT_LOSS: "Perda de peso",
};

export function formatAuditAuthor(userId: string, displayName?: string | null): string {
  if (displayName?.trim()) return displayName.trim();
  const currentUserId = getCurrentUserId();
  if (currentUserId && currentUserId === userId) {
    return "Você (coach)";
  }
  return "Coach";
}

export const STATUS_LABEL: Record<DietStatus, string> = {
  DRAFT: "Rascunho",
  IN_REVIEW: "Em revisão",
  APPROVED: "Aprovada",
  ARCHIVED: "Arquivada",
};

export const FOOD_SOURCE_LABEL: Record<FoodSource, string> = {
  TACO: "TACO",
  CUSTOM: "Personalizado",
  USDA: "USDA",
};

export const FOOD_KIND_LABEL: Record<FoodKind, string> = {
  FOOD: "Alimento",
  SUPPLEMENT_CALORIC: "Suplemento calórico",
};

export const FOOD_STATE_LABEL: Record<FoodState, string> = {
  RAW: "Cru",
  AS_SERVED: "Como servido",
};

// Formato do backend (DietResponse).
export type ApiDiet = {
  id: string;
  coachId: string;
  athleteId: string;
  objective: DietObjective;
  calories: number;
  protein: number;
  carbohydrates: number;
  fat: number;
  status: DietStatus;
  version: number;
  previousVersionId: string | null;
  changeReason: string | null;
  createdAt: string;
  updatedAt: string;
  readOnly: boolean;
  deleted: boolean;
  createdBy: string;
  updatedBy: string;
  meals?: Meal[];
  /** Contrato T-112 (#254): metas prescritas separadas dos totais calculados. */
  targets?: Macronutrients;
  totals?: Macronutrients;
  warnings?: DietWarning[];
};

export function toDietVersion(d: ApiDiet): DietVersion {
  const { calories, protein, carbohydrates, fat, meals, targets, totals, warnings, ...rest } = d;
  const legacyMacros: Macronutrients = { calories, protein, carbohydrates, fat };
  const resolvedTargets = targets ?? legacyMacros;
  return {
    ...rest,
    macros: resolvedTargets,
    targets: resolvedTargets,
    meals: meals ?? [],
    totals: totals ?? resolvedTargets,
    warnings: warnings ?? [],
  };
}

function toApiBody(payload: CreateDietPayload) {
  return { objective: payload.objective, ...payload.macros };
}

// --- Chamadas ----------------------------------------------------------------

async function listDiets(athleteId: string): Promise<DietVersion[]> {
  const { data } = await apiClient.get<ApiDiet[]>("/diets/history", {
    params: { athleteId },
  });
  return data.map(toDietVersion);
}

async function getCurrentAthleteDiet(athleteId: string): Promise<DietVersion | null> {
  try {
    const { data } = await apiClient.get<ApiDiet>("/diets", { params: { athleteId } });
    return toDietVersion(data);
  } catch (error) {
    // For an athlete, this endpoint returns 404 when no approved diet exists.
    // Keep authorization and session errors visible to the page.
    if (error && typeof error === "object" && "response" in error) {
      const response = (error as { response?: { status?: number } }).response;
      if (response?.status === 404) return null;
    }
    throw error;
  }
}

async function createDiet(
  athleteId: string,
  payload: CreateDietPayload
): Promise<DietVersion> {
  const { data } = await apiClient.post<ApiDiet>("/diets", {
    athleteId,
    ...toApiBody(payload),
  });
  return toDietVersion(data);
}

// Cria a próxima versão a partir de `versionId`; o backend congela a versão
// de origem (readOnly). Nunca é um update — é um POST de nova versão.
async function createDietVersion(
  _athleteId: string,
  versionId: string,
  payload: CreateDietVersionPayload
): Promise<DietVersion> {
  const { data } = await apiClient.post<ApiDiet>(`/diets/${versionId}/versions`, {
    ...toApiBody(payload),
    changeReason: payload.changeReason,
  });
  return toDietVersion(data);
}

async function changeDietStatus(
  _athleteId: string,
  versionId: string,
  payload: ChangeDietStatusPayload
): Promise<DietVersion> {
  const { data } = await apiClient.post<ApiDiet>(`/diets/${versionId}/status`, payload);
  return toDietVersion(data);
}

// --- Balanço energético (T-030) ---------------------------------------------

export type EnergyClassification = "DEFICIT" | "MAINTENANCE" | "SURPLUS";

// Calorias da dieta atual contra o GET da avaliação mais recente. Calculado
// pelo núcleo (GET /diets/energy-balance?athleteId=) — o front só exibe.
export type EnergyBalance = {
  dietId: string;
  calories: number;
  tmbKcal: number;
  neatKcal?: number;
  tefKcal?: number;
  trainingKcal?: number;
  getKcal: number;
  balanceKcal: number; // calorias da dieta - GET; negativo = déficit
  balancePercent: number;
  classification: EnergyClassification;
  basedOnAssessmentDate: string; // ISO yyyy-mm-dd
  weightKg: number;
};

export const CLASSIFICATION_LABEL: Record<EnergyClassification, string> = {
  DEFICIT: "Déficit",
  MAINTENANCE: "Manutenção",
  SURPLUS: "Superávit",
};

async function getEnergyBalance(athleteId: string): Promise<EnergyBalance> {
  const { data } = await apiClient.get<EnergyBalance>("/diets/energy-balance", {
    params: { athleteId },
  });
  return data;
}

async function getDietById(dietId: string): Promise<DietVersion> {
  const { data } = await apiClient.get<ApiDiet>(`/diets/${dietId}`);
  return toDietVersion(data);
}

async function getDietEnergyBalance(dietId: string): Promise<EnergyBalance> {
  const { data } = await apiClient.get<EnergyBalance>(`/diets/${dietId}/energy-balance`);
  return data;
}

async function addMeal(dietId: string, payload: AddMealPayload): Promise<DietVersion> {
  const { data } = await apiClient.post<ApiDiet>(`/diets/${dietId}/meals`, payload);
  return toDietVersion(data);
}

async function addMealItem(
  dietId: string,
  mealId: string,
  payload: AddMealItemPayload
): Promise<DietVersion> {
  const { data } = await apiClient.post<ApiDiet>(
    `/diets/${dietId}/meals/${mealId}/items`,
    payload
  );
  return toDietVersion(data);
}

/** Contrato assumido T-112 (#254): PUT /diets/{dietId}/meals/{mealId}/items/{itemId}. */
async function updateMealItem(
  dietId: string,
  mealId: string,
  itemId: string,
  payload: UpdateMealItemPayload
): Promise<DietVersion> {
  const { data } = await apiClient.put<ApiDiet>(
    `/diets/${dietId}/meals/${mealId}/items/${itemId}`,
    payload
  );
  return toDietVersion(data);
}

async function removeMealItem(
  dietId: string,
  mealId: string,
  itemId: string
): Promise<DietVersion> {
  const { data } = await apiClient.delete<ApiDiet>(
    `/diets/${dietId}/meals/${mealId}/items/${itemId}`
  );
  return toDietVersion(data);
}

async function removeMeal(dietId: string, mealId: string): Promise<DietVersion> {
  const { data } = await apiClient.delete<ApiDiet>(`/diets/${dietId}/meals/${mealId}`);
  return toDietVersion(data);
}

async function duplicateMeal(
  dietId: string,
  mealId: string,
  payload: DuplicateMealPayload = {}
): Promise<DietVersion> {
  const { data } = await apiClient.post<ApiDiet>(
    `/diets/${dietId}/meals/${mealId}/duplicate`,
    payload
  );
  return toDietVersion(data);
}

// Versão corrente da cadeia: a única que o domínio permite mutar (não está
// readOnly nem deleted). Na prática é sempre a de maior número — v(n) vira
// readOnly assim que v(n+1) é criada a partir dela.
export function findCurrentDietVersion(
  versions: DietVersion[]
): DietVersion | undefined {
  return [...versions]
    .sort((a, b) => b.version - a.version)
    .find((v) => !v.readOnly && !v.deleted);
}

// --- Hooks -----------------------------------------------------------------

export function useDiets(athleteId: string) {
  return useQuery({
    queryKey: ["diets", athleteId],
    queryFn: () => listDiets(athleteId),
    enabled: Boolean(athleteId),
  });
}

export function useCurrentAthleteDiet(athleteId: string) {
  return useQuery({
    queryKey: ["diets", "current-athlete", athleteId],
    queryFn: () => getCurrentAthleteDiet(athleteId),
    enabled: Boolean(athleteId),
    retry: false,
  });
}

export function useCreateDiet(athleteId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: CreateDietPayload) => createDiet(athleteId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["diets", athleteId] });
    },
  });
}

export function useCreateDietVersion(athleteId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      versionId,
      payload,
    }: {
      versionId: string;
      payload: CreateDietVersionPayload;
    }) => createDietVersion(athleteId, versionId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["diets", athleteId] });
    },
  });
}

export function useChangeDietStatus(athleteId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      versionId,
      payload,
    }: {
      versionId: string;
      payload: ChangeDietStatusPayload;
    }) => changeDietStatus(athleteId, versionId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["diets", athleteId] });
    },
  });
}

// 404 (atleta sem dieta) e 409 (sem avaliação) são estados esperados da tela,
// não falhas transitórias: sem retry.
export function useEnergyBalance(athleteId: string) {
  return useQuery({
    queryKey: ["diets", "energy-balance", athleteId],
    queryFn: () => getEnergyBalance(athleteId),
    enabled: Boolean(athleteId),
    retry: false,
  });
}

export function useDiet(dietId: string) {
  return useQuery({
    queryKey: ["diets", "detail", dietId],
    queryFn: () => getDietById(dietId),
    enabled: Boolean(dietId),
  });
}

// 404 (dieta não encontrada) e 409 (sem avaliação) são estados esperados da tela.
export function useDietEnergyBalance(dietId: string) {
  return useQuery({
    queryKey: ["diets", "energy-balance", "diet", dietId],
    queryFn: () => getDietEnergyBalance(dietId),
    enabled: Boolean(dietId),
    retry: false,
  });
}

function invalidateDietQueries(
  queryClient: ReturnType<typeof useQueryClient>,
  athleteId: string,
  dietId: string
) {
  queryClient.invalidateQueries({ queryKey: ["diets", athleteId] });
  queryClient.invalidateQueries({ queryKey: ["diets", "detail", dietId] });
  queryClient.invalidateQueries({ queryKey: ["diets", "energy-balance", athleteId] });
  queryClient.invalidateQueries({ queryKey: ["diets", "energy-balance", "diet", dietId] });
}

export function useAddMeal(athleteId: string, dietId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: AddMealPayload) => addMeal(dietId, payload),
    onSuccess: () => invalidateDietQueries(queryClient, athleteId, dietId),
  });
}

export function useAddMealItem(athleteId: string, dietId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ mealId, payload }: { mealId: string; payload: AddMealItemPayload }) =>
      addMealItem(dietId, mealId, payload),
    onSuccess: () => invalidateDietQueries(queryClient, athleteId, dietId),
  });
}

export function useUpdateMealItem(athleteId: string, dietId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      mealId,
      itemId,
      payload,
    }: {
      mealId: string;
      itemId: string;
      payload: UpdateMealItemPayload;
    }) => updateMealItem(dietId, mealId, itemId, payload),
    onSuccess: () => invalidateDietQueries(queryClient, athleteId, dietId),
  });
}

export function useRemoveMealItem(athleteId: string, dietId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ mealId, itemId }: { mealId: string; itemId: string }) =>
      removeMealItem(dietId, mealId, itemId),
    onSuccess: () => invalidateDietQueries(queryClient, athleteId, dietId),
  });
}

export function useRemoveMeal(athleteId: string, dietId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (mealId: string) => removeMeal(dietId, mealId),
    onSuccess: () => invalidateDietQueries(queryClient, athleteId, dietId),
  });
}

export function useDuplicateMeal(dietId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      mealId,
      payload,
    }: {
      mealId: string;
      payload?: DuplicateMealPayload;
    }) => duplicateMeal(dietId, mealId, payload),
    onSuccess: (updatedDiet) =>
      invalidateDietQueries(queryClient, updatedDiet.athleteId, dietId),
  });
}

// --- Catálogo de alimentos TACO / CUSTOM (T-086 / Issue #191) --------------

export type FoodCatalogItem = {
  id: string;
  tacoId: string | null;
  name: string;
  category: string;
  macrosPer100g: Macronutrients;
  ediblePortionPercent: number;
  householdMeasure: string | null;
  householdMeasureGrams: number | null;
  source: FoodSource;
  stateDefault: FoodState;
  coachId: string | null;
  coachApproved: boolean;
};

export type FoodPage = {
  content: FoodCatalogItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type FoodSearchParams = {
  query?: string;
  category?: string;
  page?: number;
  size?: number;
};

export async function searchFoods(
  params: FoodSearchParams,
  signal?: AbortSignal
): Promise<FoodPage> {
  const { data } = await apiClient.get<FoodPage>("/foods", {
    params: {
      ...(params.query?.trim() ? { query: params.query.trim() } : {}),
      ...(params.category?.trim() ? { category: params.category.trim() } : {}),
      page: params.page ?? 0,
      size: params.size ?? 20,
    },
    signal,
  });
  return data;
}

export function useFoodSearch(
  params: FoodSearchParams & { enabled?: boolean }
) {
  const query = params.query?.trim() ?? "";
  const category = params.category?.trim() ?? "";
  const page = params.page ?? 0;
  const size = params.size ?? 20;
  const enabled = params.enabled ?? query.length > 0;

  return useQuery({
    queryKey: ["foods", { query, category, page, size }],
    queryFn: ({ signal }) => searchFoods({ query, category, page, size }, signal),
    enabled,
  });
}

export function scaleFoodMacros(
  macrosPer100g: Macronutrients,
  quantityG: number
): Macronutrients {
  if (!Number.isFinite(quantityG) || quantityG <= 0) {
    return { calories: 0, protein: 0, carbohydrates: 0, fat: 0 };
  }
  const factor = quantityG / 100;
  return {
    calories: Number((macrosPer100g.calories * factor).toFixed(1)),
    protein: Number((macrosPer100g.protein * factor).toFixed(1)),
    carbohydrates: Number((macrosPer100g.carbohydrates * factor).toFixed(1)),
    fat: Number((macrosPer100g.fat * factor).toFixed(1)),
  };
}

// --- Helpers puros (T-085 / T-092 / T-095) -----------------------------------

export type MacroKey = "protein" | "carbohydrates" | "fat";

export type DerivedMacros = {
  kcalFromMacros: number;
  calorieDeltaPct: number;
  hasCalorieInconsistency: boolean;
  zeroMacros: MacroKey[];
  proteinPct: number;
  carbsPct: number;
  fatPct: number;
  proteinPerKg?: number;
  carbsPerKg?: number;
  fatPerKg?: number;
  kcalPerKg?: number;
};

/**
 * Calcula métricas derivadas de macronutrientes: calorias pela regra 4/4/9,
 * divergência percentual em relação às calorias informadas, macros zerados,
 * distribuição percentual e, opcionalmente, valores por kg de peso corporal.
 */
export function computeDerivedMacros(
  macros: Macronutrients,
  weightKg?: number | null
): DerivedMacros {
  const proteinKcal = macros.protein * 4;
  const carbsKcal = macros.carbohydrates * 4;
  const fatKcal = macros.fat * 9;
  const kcalFromMacros = proteinKcal + carbsKcal + fatKcal;

  const calorieDeltaPct =
    macros.calories > 0
      ? ((kcalFromMacros - macros.calories) / macros.calories) * 100
      : kcalFromMacros > 0
        ? 100
        : 0;

  const hasCalorieInconsistency =
    kcalFromMacros > 0 && (macros.calories <= 0 || Math.abs(calorieDeltaPct) > 5);

  const zeroMacros = (["protein", "carbohydrates", "fat"] as const).filter(
    (key) => macros[key] === 0
  );

  const proteinPct = kcalFromMacros > 0 ? (proteinKcal / kcalFromMacros) * 100 : 0;
  const carbsPct = kcalFromMacros > 0 ? (carbsKcal / kcalFromMacros) * 100 : 0;
  const fatPct = kcalFromMacros > 0 ? (fatKcal / kcalFromMacros) * 100 : 0;

  const result: DerivedMacros = {
    kcalFromMacros,
    calorieDeltaPct,
    hasCalorieInconsistency,
    zeroMacros,
    proteinPct,
    carbsPct,
    fatPct,
  };

  if (weightKg != null && weightKg > 0) {
    result.proteinPerKg = macros.protein / weightKg;
    result.carbsPerKg = macros.carbohydrates / weightKg;
    result.fatPerKg = macros.fat / weightKg;
    result.kcalPerKg = macros.calories / weightKg;
  }

  return result;
}

export type DiffStatus = "ADDED" | "REMOVED" | "CHANGED" | "UNCHANGED";

export type MealItemDiff = {
  status: DiffStatus;
  name: string;
  previous: MealItem | null;
  current: MealItem | null;
  quantityDeltaG: number;
  caloriesDelta: number;
  proteinDelta: number;
  carbohydratesDelta: number;
  fatDelta: number;
};

export type MealDiff = {
  status: DiffStatus;
  name: string;
  order: number;
  previous: Meal | null;
  current: Meal | null;
  items: MealItemDiff[];
};

export type DietVersionDiff = {
  previousVersion: number;
  currentVersion: number;
  macroDeltas: Macronutrients;
  meals: MealDiff[];
};

function normalizeText(value: string): string {
  return value.trim().toLowerCase().replace(/\s+/g, " ");
}

function targetsEqual(a: MealTarget | null, b: MealTarget | null): boolean {
  if (a === b) return true;
  if (!a || !b) return false;
  return (
    a.calories === b.calories &&
    a.protein === b.protein &&
    a.carbohydrates === b.carbohydrates &&
    a.fat === b.fat
  );
}

function mealItemsEqual(a: MealItem, b: MealItem): boolean {
  return (
    a.name === b.name &&
    a.source === b.source &&
    a.kind === b.kind &&
    a.state === b.state &&
    a.quantityG === b.quantityG &&
    a.householdMeasure === b.householdMeasure &&
    a.preparation === b.preparation &&
    a.calories === b.calories &&
    a.protein === b.protein &&
    a.carbohydrates === b.carbohydrates &&
    a.fat === b.fat
  );
}

function findMatchingItemIndex(
  target: MealItem,
  candidates: MealItem[],
  usedIndices: Set<number>
): number {
  const byId = candidates.findIndex((c, idx) => !usedIndices.has(idx) && c.id === target.id);
  if (byId !== -1) return byId;

  if (target.foodId) {
    const byFoodId = candidates.findIndex(
      (c, idx) =>
        !usedIndices.has(idx) &&
        c.foodId === target.foodId &&
        c.state === target.state &&
        c.kind === target.kind
    );
    if (byFoodId !== -1) return byFoodId;
  }

  const normalized = normalizeText(target.name);
  return candidates.findIndex(
    (c, idx) =>
      !usedIndices.has(idx) &&
      normalizeText(c.name) === normalized &&
      c.state === target.state &&
      c.kind === target.kind
  );
}

function diffMealItems(prevItems: MealItem[], currItems: MealItem[]): MealItemDiff[] {
  const usedPrev = new Set<number>();
  const diffs: MealItemDiff[] = [];

  for (const curr of currItems) {
    const matchIdx = findMatchingItemIndex(curr, prevItems, usedPrev);
    if (matchIdx === -1) {
      diffs.push({
        status: "ADDED",
        name: curr.name,
        previous: null,
        current: curr,
        quantityDeltaG: curr.quantityG,
        caloriesDelta: curr.calories,
        proteinDelta: curr.protein,
        carbohydratesDelta: curr.carbohydrates,
        fatDelta: curr.fat,
      });
    } else {
      usedPrev.add(matchIdx);
      const prev = prevItems[matchIdx];
      diffs.push({
        status: mealItemsEqual(prev, curr) ? "UNCHANGED" : "CHANGED",
        name: curr.name,
        previous: prev,
        current: curr,
        quantityDeltaG: curr.quantityG - prev.quantityG,
        caloriesDelta: curr.calories - prev.calories,
        proteinDelta: curr.protein - prev.protein,
        carbohydratesDelta: curr.carbohydrates - prev.carbohydrates,
        fatDelta: curr.fat - prev.fat,
      });
    }
  }

  prevItems.forEach((prev, idx) => {
    if (!usedPrev.has(idx)) {
      diffs.push({
        status: "REMOVED",
        name: prev.name,
        previous: prev,
        current: null,
        quantityDeltaG: -prev.quantityG,
        caloriesDelta: -prev.calories,
        proteinDelta: -prev.protein,
        carbohydratesDelta: -prev.carbohydrates,
        fatDelta: -prev.fat,
      });
    }
  });

  return diffs;
}

function findMatchingMealIndex(
  target: Meal,
  candidates: Meal[],
  usedIndices: Set<number>
): number {
  const byId = candidates.findIndex((c, idx) => !usedIndices.has(idx) && c.id === target.id);
  if (byId !== -1) return byId;

  const normalized = normalizeText(target.name);
  const byNameAndOrder = candidates.findIndex(
    (c, idx) =>
      !usedIndices.has(idx) &&
      normalizeText(c.name) === normalized &&
      c.order === target.order
  );
  if (byNameAndOrder !== -1) return byNameAndOrder;

  return candidates.findIndex(
    (c, idx) => !usedIndices.has(idx) && normalizeText(c.name) === normalized
  );
}

/**
 * Compara duas versões de dieta (`previous` e `current`), retornando os deltas
 * de macronutrientes e o diff refeição a refeição e item a item (T-092).
 */
export function diffDietVersions(
  previous: DietVersion,
  current: DietVersion
): DietVersionDiff {
  const prevTotals = previous.totals ?? previous.macros;
  const currTotals = current.totals ?? current.macros;
  const macroDeltas: Macronutrients = {
    calories: currTotals.calories - prevTotals.calories,
    protein: currTotals.protein - prevTotals.protein,
    carbohydrates: currTotals.carbohydrates - prevTotals.carbohydrates,
    fat: currTotals.fat - prevTotals.fat,
  };

  const prevMeals = previous.meals ?? [];
  const currMeals = current.meals ?? [];
  const usedPrev = new Set<number>();
  const meals: MealDiff[] = [];

  for (const curr of currMeals) {
    const matchIdx = findMatchingMealIndex(curr, prevMeals, usedPrev);
    if (matchIdx === -1) {
      meals.push({
        status: "ADDED",
        name: curr.name,
        order: curr.order,
        previous: null,
        current: curr,
        items: diffMealItems([], curr.items),
      });
    } else {
      usedPrev.add(matchIdx);
      const prev = prevMeals[matchIdx];
      const itemDiffs = diffMealItems(prev.items, curr.items);
      const metadataChanged =
        prev.name !== curr.name ||
        prev.order !== curr.order ||
        prev.time !== curr.time ||
        prev.notes !== curr.notes ||
        !targetsEqual(prev.target, curr.target);
      const itemsChanged = itemDiffs.some((item) => item.status !== "UNCHANGED");

      meals.push({
        status: metadataChanged || itemsChanged ? "CHANGED" : "UNCHANGED",
        name: curr.name,
        order: curr.order,
        previous: prev,
        current: curr,
        items: itemDiffs,
      });
    }
  }

  prevMeals.forEach((prev, idx) => {
    if (!usedPrev.has(idx)) {
      meals.push({
        status: "REMOVED",
        name: prev.name,
        order: prev.order,
        previous: prev,
        current: null,
        items: diffMealItems(prev.items, []),
      });
    }
  });

  meals.sort((a, b) => a.order - b.order);

  return {
    previousVersion: previous.version,
    currentVersion: current.version,
    macroDeltas,
    meals,
  };
}

export type ShoppingListItem = {
  key: string;
  name: string;
  state: FoodState;
  kind: FoodKind;
  totalQuantityG: number;
  householdMeasures: string[];
  occurrences: number;
};

export type ShoppingList = {
  foods: ShoppingListItem[];
  supplements: ShoppingListItem[];
};

function groupShoppingItems(items: MealItem[]): ShoppingListItem[] {
  const grouped = new Map<string, ShoppingListItem>();

  for (const item of items) {
    const key = `${normalizeText(item.name)}::${item.state}`;
    const existing = grouped.get(key);
    const measure = item.householdMeasure?.trim();

    if (existing) {
      existing.totalQuantityG += item.quantityG;
      existing.occurrences += 1;
      if (measure && !existing.householdMeasures.includes(measure)) {
        existing.householdMeasures.push(measure);
      }
    } else {
      grouped.set(key, {
        key,
        name: item.name.trim(),
        state: item.state,
        kind: item.kind,
        totalQuantityG: item.quantityG,
        householdMeasures: measure ? [measure] : [],
        occurrences: 1,
      });
    }
  }

  return Array.from(grouped.values()).sort((a, b) => a.name.localeCompare(b.name));
}

/**
 * Gera a lista de compras consolidada a partir das refeições (T-095): agrupa
 * alimentos (`FOOD`) por nome normalizado + estado somando `quantityG` e
 * reunindo medidas caseiras, e separa suplementos calóricos (`SUPPLEMENT_CALORIC`).
 */
export function buildShoppingList(meals: Meal[]): ShoppingList {
  const allItems = meals.flatMap((meal) => meal.items);
  const foodItems = allItems.filter((item) => item.kind === "FOOD");
  const supplementItems = allItems.filter((item) => item.kind === "SUPPLEMENT_CALORIC");

  return {
    foods: groupShoppingItems(foodItems),
    supplements: groupShoppingItems(supplementItems),
  };
}

// --- Avisos nutricionais e faixas de referência (T-094 / DietWarning) ---------

export type DietWarningContext = {
  weightKg?: number | null;
  tmbKcal?: number | null;
  getKcal?: number | null;
  fiberG?: number | null;
};

const SEVERITY_RANK: Record<DietWarningSeverity, number> = {
  CRITICAL: 0,
  WARNING: 1,
  INFO: 2,
};

/**
 * Calcula avisos nutricionais imediatos no editor/painel, mantendo coerência
 * com `Diet.generateWarnings` e `Macronutrients.isConsistent` do backend (T-087).
 * Os avisos são informativos e nunca bloqueiam a decisão do coach.
 */
export function computeDietWarnings(
  macros: Macronutrients,
  context: DietWarningContext = {}
): DietWarning[] {
  const warnings: DietWarning[] = [];
  const { weightKg, tmbKcal, getKcal, fiberG } = context;

  if (macros.carbohydrates === 0) {
    warnings.push({
      code: "ZERO_CARBOHYDRATE",
      severity: "WARNING",
      message:
        "Carboidrato zerado por estratégia (ex.: cetogênica, peak week); monitorar desempenho e hidratação.",
    });
  }

  if (macros.fat === 0) {
    warnings.push({
      code: "ZERO_FAT",
      severity: "WARNING",
      message:
        "Gordura zerada; risco de deficiência de ácidos graxos essenciais e vitaminas lipossolúveis.",
    });
  }

  if (macros.protein === 0) {
    warnings.push({
      code: "ZERO_PROTEIN",
      severity: "CRITICAL",
      message:
        "Proteína zerada é incompatível com saúde e performance; revisar prescrição.",
    });
  }

  const calculatedCalories =
    macros.protein * 4 + macros.carbohydrates * 4 + macros.fat * 9;
  if (macros.calories > 0 && calculatedCalories > 0) {
    const delta = Math.abs(macros.calories - calculatedCalories);
    const tolerance = Math.max(macros.calories * 0.05, 50);
    if (delta > tolerance) {
      const pct = (delta / calculatedCalories) * 100;
      warnings.push({
        code: "MACRO_CALORIE_MISMATCH",
        severity: "WARNING",
        message: `Calorias declaradas (${Math.round(macros.calories)}) divergem de 4/4/9 (${Math.round(calculatedCalories)}): delta ${Math.round(delta)} kcal (${pct.toFixed(1)}%).`,
      });
    }
  }

  if (tmbKcal != null && tmbKcal > 0 && macros.calories > 0 && macros.calories < tmbKcal) {
    warnings.push({
      code: "LOW_CALORIES_VS_TMB",
      severity: "WARNING",
      message: `Calorias da dieta (${Math.round(macros.calories)}) abaixo da TMB (${Math.round(tmbKcal)}); risco de adaptação metabólica.`,
    });
  }

  if (getKcal != null && getKcal > 0 && macros.calories > 0) {
    const balancePercent = ((macros.calories - getKcal) / getKcal) * 100;
    if (balancePercent < -25) {
      warnings.push({
        code: "AGGRESSIVE_DEFICIT",
        severity: "WARNING",
        message: `Déficit agressivo (${balancePercent.toFixed(1)}% do GET); considerar abordagem mais conservadora.`,
      });
    }
  }

  if (weightKg != null && weightKg > 0) {
    const proteinGPerKg = macros.protein / weightKg;
    if (proteinGPerKg > 0 && proteinGPerKg < 1.6) {
      warnings.push({
        code: "PROTEIN_BELOW_RANGE",
        severity: "WARNING",
        message: `Proteína (${proteinGPerKg.toFixed(1)} g/kg) abaixo da faixa recomendada (1,6–2,2 g/kg).`,
      });
    }

    const fatGPerKg = macros.fat / weightKg;
    if (fatGPerKg > 0 && fatGPerKg < 0.5) {
      warnings.push({
        code: "FAT_BELOW_RANGE",
        severity: "WARNING",
        message: `Gordura (${fatGPerKg.toFixed(1)} g/kg) abaixo do mínimo recomendado (0,5 g/kg).`,
      });
    }
  }

  if (fiberG != null && fiberG >= 0 && fiberG < 25) {
    warnings.push({
      code: "FIBER_BELOW_RECOMMENDATION",
      severity: "INFO",
      message: `Fibras (${Math.round(fiberG)} g) abaixo da recomendação (25–38 g/dia).`,
    });
  }

  return sortDietWarnings(warnings);
}

export function sortDietWarnings(warnings: DietWarning[]): DietWarning[] {
  return [...warnings].sort(
    (a, b) => SEVERITY_RANK[a.severity] - SEVERITY_RANK[b.severity]
  );
}

/**
 * Mescla warnings vindos do backend com warnings calculados localmente no editor,
 * evitando duplicidade pelo código e ordenando por severidade (CRITICAL -> WARNING -> INFO).
 */
export function mergeDietWarnings(
  backendWarnings: DietWarning[],
  computedWarnings: DietWarning[]
): DietWarning[] {
  const byCode = new Map<DietWarningCode, DietWarning>();
  for (const warning of computedWarnings) {
    byCode.set(warning.code, warning);
  }
  for (const warning of backendWarnings) {
    byCode.set(warning.code, warning);
  }
  return sortDietWarnings(Array.from(byCode.values()));
}

export function hasRelevantDietWarnings(warnings: DietWarning[]): boolean {
  return warnings.some(
    (warning) => warning.severity === "WARNING" || warning.severity === "CRITICAL"
  );
}
