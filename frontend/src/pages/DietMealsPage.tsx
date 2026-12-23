import { FormEvent, useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Link, useParams } from "react-router-dom";
import { AppShell } from "@/layouts/AppShell";
import { COACH_NAV } from "@/lib/coach-nav";
import { Field } from "@/components/ui/Field";
import { SelectField } from "@/components/ui/SelectField";
import { Button } from "@/components/ui/Button";
import { ButtonLink } from "@/components/ui/ButtonLink";
import { Modal } from "@/components/ui/Modal";
import { ProtocolLineageBar } from "@/components/ui/ProtocolLineageBar";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { DietWarningsPanel } from "@/components/ui/DietWarningsPanel";
import { MetabolicPanel } from "@/components/ui/MetabolicPanel";
import { CardsSkeleton } from "@/components/ui/Skeleton";
import { useAthlete } from "@/lib/athletes";
import { useAssessments } from "@/lib/assessments";
import {
  AddMealItemPayload,
  AddMealPayload,
  FOOD_KIND_LABEL,
  FOOD_SOURCE_LABEL,
  FoodCatalogItem,
  FoodKind,
  FoodSource,
  FoodState,
  Meal,
  MealItem,
  OBJECTIVE_LABEL,
  QUANTITY_UNITS,
  QUANTITY_UNIT_LABEL,
  QuantityUnit,
  STATUS_LABEL,
  UpdateMealItemPayload,
  computeDerivedMacros,
  convertQuantityToGrams,
  scaleFoodMacros,
  sortDietWarnings,
  useAddMeal,
  useAddMealItem,
  useDiet,
  useDietEnergyBalance,
  useDuplicateMeal,
  useFoodSearch,
  useRemoveMeal,
  useRemoveMealItem,
  useUpdateMealItem,
} from "@/lib/diets";
import "./AthleteForm.css";
import "./AthleteDiets.css";
import "./DietEditor.css";

// T-093 — Construtor de refeições e alimentos por versão de dieta.
// Regra US-015: apenas versões em Rascunho (DRAFT) e não congeladas (readOnly = false)
// podem ter refeições ou itens adicionados/removidos.

const STATE_OPTION_LABEL: Record<FoodState, string> = {
  RAW: "Peso cru",
  AS_SERVED: "Como servido",
};

function formatNumber(value: number, suffix = ""): string {
  return `${value.toLocaleString("pt-BR", { maximumFractionDigits: 1 })}${suffix}`;
}

const nonNegativeField = z.coerce
  .number({ error: "Valor inválido" })
  .min(0, "Deve ser >= 0");

const addMealSchema = z.object({
  name: z.string().trim().min(1, "Informe o nome da refeição").max(100, "Máximo 100 caracteres"),
  order: z.coerce.number({ error: "Ordem inválida" }).int("Deve ser inteiro").min(1, "Mínimo 1"),
  time: z.string().optional(),
  notes: z.string().optional(),
  targetCalories: z.string().optional(),
  targetProtein: z.string().optional(),
  targetCarbohydrates: z.string().optional(),
  targetFat: z.string().optional(),
});
type AddMealInput = z.input<typeof addMealSchema>;
type AddMealValues = z.output<typeof addMealSchema>;

const addItemSchema = z.object({
  name: z.string().trim().min(1, "Informe o nome do alimento").max(200, "Máximo 200 caracteres"),
  source: z.enum(["TACO", "CUSTOM", "USDA"]),
  kind: z.enum(["FOOD", "SUPPLEMENT_CALORIC"]),
  state: z.enum(["RAW", "AS_SERVED"]),
  quantityUnit: z.enum(QUANTITY_UNITS),
  quantityValue: z.coerce
    .number({ error: "Valor inválido" })
    .positive("Deve ser maior que zero"),
  householdMeasure: z.string().optional(),
  preparation: z.string().optional(),
  calories: nonNegativeField,
  protein: nonNegativeField,
  carbohydrates: nonNegativeField,
  fat: nonNegativeField,
});
type AddItemInput = z.input<typeof addItemSchema>;
type AddItemValues = z.output<typeof addItemSchema>;

function parseOptionalTargetNumber(value: string | undefined): number {
  if (!value || !value.trim()) return 0;
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : 0;
}

type AddMealFormProps = {
  nextOrder: number;
  isSubmitting: boolean;
  onAddMeal: (payload: AddMealPayload) => Promise<void>;
};

function AddMealForm({ nextOrder, isSubmitting, onAddMeal }: AddMealFormProps) {
  const [withTarget, setWithTarget] = useState(false);
  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<AddMealInput, unknown, AddMealValues>({
    resolver: zodResolver(addMealSchema),
    defaultValues: {
      name: "",
      order: nextOrder,
      time: "",
      notes: "",
    },
  });

  useEffect(() => {
    reset((prev) => ({ ...prev, order: nextOrder }));
  }, [nextOrder, reset]);

  async function onSubmit(values: AddMealValues) {
    try {
      const target = withTarget
        ? {
            calories: parseOptionalTargetNumber(values.targetCalories),
            protein: parseOptionalTargetNumber(values.targetProtein),
            carbohydrates: parseOptionalTargetNumber(values.targetCarbohydrates),
            fat: parseOptionalTargetNumber(values.targetFat),
          }
        : null;

      await onAddMeal({
        name: values.name,
        order: values.order,
        time: values.time?.trim() || null,
        notes: values.notes?.trim() || null,
        target,
      });

      reset({
        name: "",
        order: nextOrder + 1,
        time: "",
        notes: "",
        targetCalories: "",
        targetProtein: "",
        targetCarbohydrates: "",
        targetFat: "",
      });
      setWithTarget(false);
    } catch {
      setError("root", { message: "Não foi possível adicionar a refeição." });
    }
  }

  return (
    <form className="diet-meals__card" onSubmit={handleSubmit(onSubmit)} noValidate>
      <h2 className="diets__section-title" style={{ margin: 0 }}>
        Adicionar refeição
      </h2>
      <div className="diet-meals__form-grid">
        <Field
          id="new-meal-name"
          label="Nome da refeição"
          placeholder="Ex.: Café da manhã"
          error={errors.name?.message}
          {...register("name")}
        />
        <Field
          id="new-meal-order"
          label="Ordem"
          type="number"
          min={1}
          step={1}
          error={errors.order?.message}
          {...register("order")}
        />
        <Field
          id="new-meal-time"
          label="Horário (HH:mm)"
          type="time"
          error={errors.time?.message}
          {...register("time")}
        />
        <Field
          id="new-meal-notes"
          label="Observações"
          placeholder="Ex.: Pré-treino"
          error={errors.notes?.message}
          {...register("notes")}
        />
      </div>

      <label className="diet-meals__toggle">
        <input
          type="checkbox"
          checked={withTarget}
          onChange={(e) => setWithTarget(e.target.checked)}
        />
        Definir metas de macros da refeição (opcional)
      </label>

      {withTarget && (
        <div className="diet-meals__form-grid">
          <Field
            id="new-meal-target-calories"
            label="Meta calorias (kcal)"
            type="number"
            min={0}
            step="1"
            {...register("targetCalories")}
          />
          <Field
            id="new-meal-target-protein"
            label="Meta proteínas (g)"
            type="number"
            min={0}
            step="0.1"
            {...register("targetProtein")}
          />
          <Field
            id="new-meal-target-carbs"
            label="Meta carboidratos (g)"
            type="number"
            min={0}
            step="0.1"
            {...register("targetCarbohydrates")}
          />
          <Field
            id="new-meal-target-fat"
            label="Meta gorduras (g)"
            type="number"
            min={0}
            step="0.1"
            {...register("targetFat")}
          />
        </div>
      )}

      {errors.root && (
        <p className="athlete-form__error" role="alert">
          {errors.root.message}
        </p>
      )}

      <div>
        <Button type="submit" loading={isSubmitting}>
          Adicionar refeição
        </Button>
      </div>
    </form>
  );
}

type AddMealItemFormProps = {
  mealId: string;
  isSubmitting: boolean;
  onAddItem: (mealId: string, payload: AddMealItemPayload) => Promise<void>;
};

function AddMealItemForm({ mealId, isSubmitting, onAddItem }: AddMealItemFormProps) {
  const {
    register,
    handleSubmit,
    reset,
    setValue,
    watch,
    setError,
    formState: { errors },
  } = useForm<AddItemInput, unknown, AddItemValues>({
    resolver: zodResolver(addItemSchema),
    defaultValues: {
      name: "",
      source: "TACO",
      kind: "FOOD",
      state: "RAW",
      quantityUnit: "GRAM",
      householdMeasure: "",
      preparation: "",
    },
  });

  const [searchInput, setSearchInput] = useState("");
  const [debouncedQuery, setDebouncedQuery] = useState("");
  const [page, setPage] = useState(0);
  const [loadedItems, setLoadedItems] = useState<FoodCatalogItem[]>([]);
  const [selectedFood, setSelectedFood] = useState<FoodCatalogItem | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQuery(searchInput.trim());
      setPage(0);
      setLoadedItems([]);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const foodQuery = useFoodSearch({
    query: debouncedQuery,
    page,
    size: 20,
    enabled: debouncedQuery.length > 0 && !selectedFood,
  });

  useEffect(() => {
    const content = foodQuery.data?.content;
    if (!content) return;
    if (page === 0) {
      setLoadedItems(content);
    } else {
      setLoadedItems((prev) => {
        const seen = new Set(prev.map((item) => item.id));
        return [...prev, ...content.filter((item) => !seen.has(item.id))];
      });
    }
  }, [foodQuery.data, page]);

  const watchedUnit = watch("quantityUnit") as QuantityUnit;
  const watchedQuantityValue = watch("quantityValue");
  const resolvedGrams = convertQuantityToGrams(
    watchedUnit,
    Number(watchedQuantityValue),
    selectedFood?.householdMeasureGrams ?? null
  );

  useEffect(() => {
    if (!selectedFood) return;
    if (resolvedGrams == null || resolvedGrams <= 0) return;
    const scaled = scaleFoodMacros(selectedFood.macrosPer100g, resolvedGrams);
    setValue("calories", scaled.calories, { shouldValidate: true });
    setValue("protein", scaled.protein, { shouldValidate: true });
    setValue("carbohydrates", scaled.carbohydrates, { shouldValidate: true });
    setValue("fat", scaled.fat, { shouldValidate: true });
  }, [selectedFood, resolvedGrams, setValue]);

  function handleSelectFood(food: FoodCatalogItem) {
    setSelectedFood(food);
    setSearchInput(food.name);
    setLoadedItems([]);

    const defaultQty = food.householdMeasureGrams && food.householdMeasureGrams > 0
      ? food.householdMeasureGrams
      : 100;
    const scaled = scaleFoodMacros(food.macrosPer100g, defaultQty);
    const inferredKind: FoodKind = /suplement/i.test(food.category) || /\bwhey\b/i.test(food.name)
      ? "SUPPLEMENT_CALORIC"
      : "FOOD";

    setValue("name", food.name, { shouldValidate: true });
    setValue("source", food.source, { shouldValidate: true });
    setValue("kind", inferredKind, { shouldValidate: true });
    setValue("state", food.stateDefault, { shouldValidate: true });
    setValue("quantityUnit", "GRAM", { shouldValidate: true });
    setValue("quantityValue", defaultQty, { shouldValidate: true });
    setValue("householdMeasure", food.householdMeasure ?? "", { shouldValidate: true });
    setValue("calories", scaled.calories, { shouldValidate: true });
    setValue("protein", scaled.protein, { shouldValidate: true });
    setValue("carbohydrates", scaled.carbohydrates, { shouldValidate: true });
    setValue("fat", scaled.fat, { shouldValidate: true });
  }

  function handleClearSelectedFood() {
    setSelectedFood(null);
    setSearchInput("");
    setDebouncedQuery("");
    setLoadedItems([]);
  }

  async function onSubmit(values: AddItemValues) {
    try {
      const unitGrams = convertQuantityToGrams(
        values.quantityUnit,
        values.quantityValue,
        selectedFood?.householdMeasureGrams ?? null
      );

      await onAddItem(mealId, {
        ...(selectedFood ? { foodId: selectedFood.id } : {}),
        name: values.name,
        source: values.source as FoodSource,
        kind: values.kind as FoodKind,
        state: values.state as FoodState,
        ...(values.quantityUnit === "GRAM"
          ? { quantityG: values.quantityValue }
          : {
              quantityUnit: values.quantityUnit,
              quantityValue: values.quantityValue,
              ...(unitGrams != null ? { quantityG: unitGrams } : {}),
            }),
        householdMeasure: values.householdMeasure?.trim() || null,
        preparation: values.preparation?.trim() || null,
        ...(selectedFood?.category ? { foodGroup: selectedFood.category } : {}),
        calories: values.calories,
        protein: values.protein,
        carbohydrates: values.carbohydrates,
        fat: values.fat,
      });

      setSelectedFood(null);
      setSearchInput("");
      setDebouncedQuery("");
      setLoadedItems([]);
      reset({
        name: "",
        source: values.source,
        kind: values.kind,
        state: values.state,
        quantityUnit: "GRAM",
        householdMeasure: "",
        preparation: "",
      });
    } catch {
      setError("root", { message: "Não foi possível adicionar o item." });
    }
  }

  const foodSearchErrorStatus =
    foodQuery.error && typeof foodQuery.error === "object" && "response" in foodQuery.error
      ? (foodQuery.error as { response?: { status?: number } }).response?.status
      : undefined;

  const hasMoreResults =
    foodQuery.data != null && foodQuery.data.page + 1 < foodQuery.data.totalPages;

  return (
    <form className="diet-meals__inline-form" onSubmit={handleSubmit(onSubmit)} noValidate>
      <h4>Adicionar alimento ou suplemento</h4>

      <div className="diet-meals__catalog-box">
        <Field
          id={`meal-${mealId}-food-search`}
          label="Buscar no catálogo TACO"
          placeholder="Digite para buscar (ex.: Frango, Arroz, Aveia)…"
          value={searchInput}
          onChange={(event) => {
            if (selectedFood) setSelectedFood(null);
            setSearchInput(event.target.value);
          }}
        />

        {selectedFood ? (
          <div className="diet-meals__selected-food" role="status">
            <span>
              Catálogo: <strong>{selectedFood.name}</strong> ({FOOD_SOURCE_LABEL[selectedFood.source]} ·{" "}
              {formatNumber(selectedFood.macrosPer100g.calories, " kcal")}/100 g)
            </span>
            <button
              type="button"
              className="diet-meals__clear-food"
              onClick={handleClearSelectedFood}
            >
              Limpar seleção
            </button>
          </div>
        ) : debouncedQuery.length > 0 ? (
          <div className="diet-meals__catalog-results" aria-live="polite">
            {foodQuery.isFetching && loadedItems.length === 0 ? (
              <p className="diet-meals__hint">Buscando alimentos no catálogo…</p>
            ) : foodQuery.isError ? (
              <p className="athlete-form__error" role="alert">
                {foodSearchErrorStatus === 401
                  ? "Sessão expirada ao consultar o catálogo."
                  : foodSearchErrorStatus === 403
                    ? "Sem permissão para consultar o catálogo."
                    : "Não foi possível buscar no catálogo TACO. Use o preenchimento manual abaixo."}
              </p>
            ) : loadedItems.length === 0 ? (
              <p className="diet-meals__hint">
                Nenhum alimento encontrado para "{debouncedQuery}". Preencha manualmente abaixo.
              </p>
            ) : (
              <>
                <ul className="diet-meals__catalog-list">
                  {loadedItems.map((food) => (
                    <li key={food.id}>
                      <button
                        type="button"
                        className="diet-meals__catalog-option"
                        onClick={() => handleSelectFood(food)}
                      >
                        <span className="diet-meals__catalog-name">{food.name}</span>
                        <span className="diet-meals__catalog-meta">
                          {food.category} · {FOOD_SOURCE_LABEL[food.source]} ·{" "}
                          {formatNumber(food.macrosPer100g.calories, " kcal")} / 100 g
                          {food.householdMeasure ? ` · ${food.householdMeasure}` : ""}
                        </span>
                      </button>
                    </li>
                  ))}
                </ul>
                {hasMoreResults && (
                  <button
                    type="button"
                    className="diet-meals__clear-food"
                    disabled={foodQuery.isFetching}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    {foodQuery.isFetching ? "Carregando…" : "Carregar mais resultados"}
                  </button>
                )}
              </>
            )}
          </div>
        ) : (
          <p className="diet-meals__hint">
            Busque no catálogo TACO acima ou preencha os campos manualmente abaixo.
          </p>
        )}
      </div>

      <div className="diet-meals__form-grid">
        <Field
          id={`meal-${mealId}-item-name`}
          label="Alimento"
          placeholder="Ex.: Peito de frango"
          error={errors.name?.message}
          {...register("name")}
        />
        <SelectField
          id={`meal-${mealId}-item-source`}
          label="Origem"
          error={errors.source?.message}
          options={(["TACO", "CUSTOM", "USDA"] as const).map((src) => ({
            value: src,
            label: FOOD_SOURCE_LABEL[src],
          }))}
          {...register("source")}
        />
        <SelectField
          id={`meal-${mealId}-item-kind`}
          label="Tipo"
          error={errors.kind?.message}
          options={(["FOOD", "SUPPLEMENT_CALORIC"] as const).map((k) => ({
            value: k,
            label: FOOD_KIND_LABEL[k],
          }))}
          {...register("kind")}
        />
        <SelectField
          id={`meal-${mealId}-item-state`}
          label="Estado"
          error={errors.state?.message}
          options={(["RAW", "AS_SERVED"] as const).map((st) => ({
            value: st,
            label: STATE_OPTION_LABEL[st],
          }))}
          {...register("state")}
        />
      </div>

      <div className="diet-meals__form-grid">
        <SelectField
          id={`meal-${mealId}-item-unit`}
          label="Unidade"
          error={errors.quantityUnit?.message}
          options={QUANTITY_UNITS.map((unit) => ({
            value: unit,
            label: QUANTITY_UNIT_LABEL[unit],
          }))}
          {...register("quantityUnit")}
        />
        <Field
          id={`meal-${mealId}-item-qty`}
          label={
            watchedUnit === "GRAM"
              ? "Quantidade (g)"
              : `Quantidade (${QUANTITY_UNIT_LABEL[watchedUnit]})`
          }
          type="number"
          step="0.1"
          error={errors.quantityValue?.message}
          {...register("quantityValue")}
        />
      </div>

      {watchedUnit !== "GRAM" && (
        <p className="diet-meals__hint" role="status">
          {resolvedGrams != null
            ? `Equivalente estimado: ${formatNumber(resolvedGrams, " g")}`
            : "Peso em gramas será calculado pelo servidor."}
        </p>
      )}

      {(() => {
        const advancedFields = (
          <>
            <div className="diet-meals__form-grid">
              <Field
                id={`meal-${mealId}-item-measure`}
                label="Medida caseira"
                placeholder="Ex.: 1 filé médio"
                error={errors.householdMeasure?.message}
                {...register("householdMeasure")}
              />
              <Field
                id={`meal-${mealId}-item-prep`}
                label="Preparo"
                placeholder="Ex.: grelhado"
                error={errors.preparation?.message}
                {...register("preparation")}
              />
            </div>

            <div className="diet-meals__form-grid">
              <Field
                id={`meal-${mealId}-item-cal`}
                label="Calorias (kcal)"
                type="number"
                step="0.1"
                error={errors.calories?.message}
                {...register("calories")}
              />
              <Field
                id={`meal-${mealId}-item-prot`}
                label="Proteínas (g)"
                type="number"
                step="0.1"
                error={errors.protein?.message}
                {...register("protein")}
              />
              <Field
                id={`meal-${mealId}-item-carb`}
                label="Carboidratos (g)"
                type="number"
                step="0.1"
                error={errors.carbohydrates?.message}
                {...register("carbohydrates")}
              />
              <Field
                id={`meal-${mealId}-item-fat`}
                label="Gorduras (g)"
                type="number"
                step="0.1"
                error={errors.fat?.message}
                {...register("fat")}
              />
            </div>
          </>
        );

        return selectedFood ? (
          <details className="diet-meals__advanced-details">
            <summary className="diet-meals__advanced-summary">
              Ajustar macros e preparo manualmente
            </summary>
            <div className="diet-meals__advanced-body">{advancedFields}</div>
          </details>
        ) : (
          advancedFields
        );
      })()}

      {errors.root && (
        <p className="athlete-form__error" role="alert">
          {errors.root.message}
        </p>
      )}

      <div>
        <Button type="submit" loading={isSubmitting}>
          Adicionar item
        </Button>
      </div>
    </form>
  );
}

type MealItemGroupProps = {
  title: string;
  items: MealItem[];
  isSupplement?: boolean;
  isReadOnly: boolean;
  removingItemId: string | null;
  updatingItemId: string | null;
  onUpdateItem: (itemId: string, payload: UpdateMealItemPayload) => Promise<void>;
  onRemoveItem: (itemId: string) => void;
};

function scaleItemMacros(item: MealItem, nextQuantityG: number) {
  if (item.quantityG <= 0) {
    return {
      calories: item.calories,
      protein: item.protein,
      carbohydrates: item.carbohydrates,
      fat: item.fat,
    };
  }
  const factor = nextQuantityG / item.quantityG;
  return {
    calories: Number((item.calories * factor).toFixed(1)),
    protein: Number((item.protein * factor).toFixed(1)),
    carbohydrates: Number((item.carbohydrates * factor).toFixed(1)),
    fat: Number((item.fat * factor).toFixed(1)),
  };
}

function InlineMealItemEditForm({
  item,
  isSaving,
  onSave,
  onCancel,
}: {
  item: MealItem;
  isSaving: boolean;
  onSave: (payload: UpdateMealItemPayload) => Promise<void>;
  onCancel: () => void;
}) {
  const [quantityG, setQuantityG] = useState(String(item.quantityG));
  const [householdMeasure, setHouseholdMeasure] = useState(item.householdMeasure ?? "");
  const [preparation, setPreparation] = useState(item.preparation ?? "");
  const [error, setError] = useState<string | null>(null);

  const parsedQty = Number(quantityG);
  const preview =
    Number.isFinite(parsedQty) && parsedQty > 0
      ? scaleItemMacros(item, parsedQty)
      : {
          calories: item.calories,
          protein: item.protein,
          carbohydrates: item.carbohydrates,
          fat: item.fat,
        };

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (!Number.isFinite(parsedQty) || parsedQty <= 0) {
      setError("Informe uma quantidade maior que 0.");
      return;
    }
    setError(null);
    try {
      await onSave({
        quantityG: parsedQty,
        householdMeasure: householdMeasure.trim() || null,
        preparation: preparation.trim() || null,
        ...preview,
      });
    } catch {
      setError("Não foi possível atualizar o item. Tente novamente.");
    }
  }

  return (
    <form className="diet-meals__inline-edit" onSubmit={handleSubmit}>
      <div className="athlete-form__row">
        <Field
          label="Quantidade (g)"
          type="number"
          step="0.1"
          min="0.1"
          value={quantityG}
          onChange={(e) => setQuantityG(e.target.value)}
        />
        <Field
          label="Medida caseira"
          value={householdMeasure}
          onChange={(e) => setHouseholdMeasure(e.target.value)}
        />
        <Field
          label="Preparo"
          value={preparation}
          onChange={(e) => setPreparation(e.target.value)}
        />
      </div>
      <p className="diet-meals__item-details">
        Prévia: {formatNumber(preview.calories, " kcal")} · P {formatNumber(preview.protein, "g")} ·
        C {formatNumber(preview.carbohydrates, "g")} · G {formatNumber(preview.fat, "g")}
      </p>
      {error && (
        <p className="athlete-form__error" role="alert">
          {error}
        </p>
      )}
      <div style={{ display: "flex", gap: "var(--space-2)", marginTop: "var(--space-2)" }}>
        <Button type="submit" loading={isSaving}>
          Salvar item
        </Button>
        <Button type="button" variant="ghost" onClick={onCancel} disabled={isSaving}>
          Cancelar
        </Button>
      </div>
    </form>
  );
}

function MealItemGroup({
  title,
  items,
  isSupplement = false,
  isReadOnly,
  removingItemId,
  updatingItemId,
  onUpdateItem,
  onRemoveItem,
}: MealItemGroupProps) {
  const [editingItemId, setEditingItemId] = useState<string | null>(null);
  if (items.length === 0) return null;

  return (
    <div className="diet-meals__group">
      <h4
        className={`diet-meals__group-title ${
          isSupplement ? "diet-meals__group-title--supplement" : ""
        }`}
      >
        {title}
      </h4>
      <ul className="diet-meals__item-list">
        {items.map((item) => (
          <li
            key={item.id}
            className={`diet-meals__item ${
              isSupplement ? "diet-meals__item--supplement" : ""
            }`}
          >
            {editingItemId === item.id ? (
              <InlineMealItemEditForm
                item={item}
                isSaving={updatingItemId === item.id}
                onCancel={() => setEditingItemId(null)}
                onSave={async (payload) => {
                  await onUpdateItem(item.id, payload);
                  setEditingItemId(null);
                }}
              />
            ) : (
              <>
                <div className="diet-meals__item-info">
                  <div className="diet-meals__item-name">
                    <span>{item.name}</span>
                    <span className="diet-meals__badge">{FOOD_SOURCE_LABEL[item.source]}</span>
                    <span
                      className={`diet-meals__badge ${
                        item.state === "RAW" ? "diet-meals__badge--raw" : ""
                      }`}
                    >
                      {STATE_OPTION_LABEL[item.state]}
                    </span>
                    {item.foodGroup && (
                      <span className="diet-meals__badge">{item.foodGroup}</span>
                    )}
                  </div>
                  <div className="diet-meals__item-details">
                    {item.quantityUnit &&
                    item.quantityUnit !== "GRAM" &&
                    item.quantityValue != null
                      ? `${formatNumber(item.quantityValue)} ${QUANTITY_UNIT_LABEL[item.quantityUnit]} (${formatNumber(item.quantityG, " g")})`
                      : formatNumber(item.quantityG, " g")}
                    {item.householdMeasure ? ` · ${item.householdMeasure}` : ""}
                    {item.preparation ? ` · ${item.preparation}` : ""}
                    {" · "}
                    {formatNumber(item.calories, " kcal")} · P {formatNumber(item.protein, "g")} · C{" "}
                    {formatNumber(item.carbohydrates, "g")} · G {formatNumber(item.fat, "g")}
                  </div>
                </div>
                {!isReadOnly && (
                  <div style={{ display: "flex", gap: "var(--space-2)" }}>
                    <Button
                      type="button"
                      variant="ghost"
                      aria-label={`Editar item ${item.name}`}
                      onClick={() => setEditingItemId(item.id)}
                    >
                      Editar
                    </Button>
                    <Button
                      type="button"
                      variant="ghost"
                      aria-label={`Remover item ${item.name}`}
                      disabled={removingItemId === item.id}
                      onClick={() => onRemoveItem(item.id)}
                    >
                      Remover item
                    </Button>
                  </div>
                )}
              </>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
}

type MealCardProps = {
  meal: Meal;
  isReadOnly: boolean;
  isRemovingMeal: boolean;
  isDuplicatingMeal: boolean;
  isAddingItem: boolean;
  removingItemId: string | null;
  updatingItemId: string | null;
  onDuplicateMeal: (mealId: string) => void;
  onRemoveMeal: (mealId: string) => void;
  onAddItem: (mealId: string, payload: AddMealItemPayload) => Promise<void>;
  onUpdateItem: (mealId: string, itemId: string, payload: UpdateMealItemPayload) => Promise<void>;
  onRemoveItem: (mealId: string, itemId: string) => void;
};

function MealCard({
  meal,
  isReadOnly,
  isRemovingMeal,
  isDuplicatingMeal,
  isAddingItem,
  removingItemId,
  updatingItemId,
  onDuplicateMeal,
  onRemoveMeal,
  onAddItem,
  onUpdateItem,
  onRemoveItem,
}: MealCardProps) {
  const [itemFormOpen, setItemFormOpen] = useState(meal.items.length === 0);
  const foodItems = meal.items.filter((i) => i.kind === "FOOD");
  const supplementItems = meal.items.filter((i) => i.kind === "SUPPLEMENT_CALORIC");

  return (
    <article className="diet-meals__card" aria-label={`Refeição ${meal.name}`}>
      <div className="diet-meals__card-header">
        <div>
          <div className="diet-meals__card-title">
            <span className="diets__ver">#{meal.order}</span>
            <h3>{meal.name}</h3>
            {meal.time && <span className="diet-meals__badge">{meal.time}</span>}
          </div>
          {meal.notes && <p className="diet-meals__card-meta">{meal.notes}</p>}
          {meal.totals && (
            <p className="diet-meals__card-meta diets__mono">
              Totais: {formatNumber(meal.totals.calories, " kcal")} · P{" "}
              {formatNumber(meal.totals.protein, "g")} · C{" "}
              {formatNumber(meal.totals.carbohydrates, "g")} · G{" "}
              {formatNumber(meal.totals.fat, "g")}
            </p>
          )}
          {meal.target && (
            <p className="diet-meals__card-meta diets__mono">
              Meta: {formatNumber(meal.target.calories, " kcal")} · P{" "}
              {formatNumber(meal.target.protein, "g")} · C{" "}
              {formatNumber(meal.target.carbohydrates, "g")} · G{" "}
              {formatNumber(meal.target.fat, "g")}
            </p>
          )}
        </div>
        {!isReadOnly && (
          <div className="diet-meals__card-actions">
            <Button
              type="button"
              variant="ghost"
              aria-label={`Duplicar refeição ${meal.name}`}
              disabled={isDuplicatingMeal}
              onClick={() => onDuplicateMeal(meal.id)}
            >
              Duplicar refeição
            </Button>
            <Button
              type="button"
              variant="ghost"
              aria-label={`Remover refeição ${meal.name}`}
              disabled={isRemovingMeal}
              onClick={() => onRemoveMeal(meal.id)}
            >
              Remover refeição
            </Button>
          </div>
        )}
      </div>

      {meal.items.length === 0 ? (
        <p className="diet-meals__hint">Nenhum alimento ou suplemento adicionado.</p>
      ) : (
        <>
          <MealItemGroup
            title="Alimentos"
            items={foodItems}
            isReadOnly={isReadOnly}
            removingItemId={removingItemId}
            updatingItemId={updatingItemId}
            onUpdateItem={(itemId, payload) => onUpdateItem(meal.id, itemId, payload)}
            onRemoveItem={(itemId) => onRemoveItem(meal.id, itemId)}
          />
          <MealItemGroup
            title="Suplementos calóricos"
            items={supplementItems}
            isSupplement
            isReadOnly={isReadOnly}
            removingItemId={removingItemId}
            updatingItemId={updatingItemId}
            onUpdateItem={(itemId, payload) => onUpdateItem(meal.id, itemId, payload)}
            onRemoveItem={(itemId) => onRemoveItem(meal.id, itemId)}
          />
        </>
      )}

      {!isReadOnly && (
        itemFormOpen ? (
          <div className="diet-meals__item-editor">
            {meal.items.length > 0 && (
              <div className="diet-meals__item-editor-head">
                <Button
                  type="button"
                  variant="ghost"
                  fullWidth={false}
                  onClick={() => setItemFormOpen(false)}
                >
                  Fechar formulário
                </Button>
              </div>
            )}
            <AddMealItemForm mealId={meal.id} isSubmitting={isAddingItem} onAddItem={onAddItem} />
          </div>
        ) : (
          <div className="diet-meals__item-toggle">
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={() => setItemFormOpen(true)}
            >
              + Adicionar alimento
            </Button>
          </div>
        )
      )}
    </article>
  );
}

export function DietMealsPage() {
  const { id: athleteId = "", versionId = "" } = useParams();
  const { data: athlete, isLoading: athleteLoading, isError: athleteFailed } =
    useAthlete(athleteId);
  const { data: diet, isLoading: dietLoading, isError: dietFailed } = useDiet(versionId);
  const { data: assessments } = useAssessments(athleteId);
  const energyBalanceQuery = useDietEnergyBalance(versionId);
  const [warningsAcknowledged, setWarningsAcknowledged] = useState(false);

  const addMeal = useAddMeal(athleteId, versionId);
  const duplicateMeal = useDuplicateMeal(versionId);
  const removeMeal = useRemoveMeal(athleteId, versionId);
  const addMealItem = useAddMealItem(athleteId, versionId);
  const updateMealItem = useUpdateMealItem(athleteId, versionId);
  const removeMealItem = useRemoveMealItem(athleteId, versionId);

  const loading = athleteLoading || dietLoading;
  const loadFailed = athleteFailed || dietFailed;
  const [mealPendingRemoval, setMealPendingRemoval] = useState<Meal | null>(null);

  const isReadOnly = diet ? diet.readOnly || diet.status !== "DRAFT" : true;
  const sortedMeals = diet ? [...diet.meals].sort((a, b) => a.order - b.order) : [];
  const targetMacros = diet ? (diet.targets ?? diet.macros) : null;
  const derivedTotals = diet ? computeDerivedMacros(diet.totals) : null;

  const latestAssessment = [...(assessments ?? [])].sort((a, b) =>
    b.assessmentDate.localeCompare(a.assessmentDate)
  )[0];
  const latestWeightKg = latestAssessment?.measurements.weightKg ?? null;
  const latestTmbKcal =
    energyBalanceQuery.data?.tmbKcal ?? latestAssessment?.metrics.tmbKcal ?? null;
  const latestGetKcal =
    energyBalanceQuery.data?.getKcal ?? latestAssessment?.metrics.getKcal ?? null;

  // T-114 (#256): consumir warnings estruturados retornados pelo backend sem
  // duplicar regras no frontend.
  const backendWarnings = diet ? sortDietWarnings(diet.warnings) : [];

  return (
    <AppShell navItems={COACH_NAV}>
      <div className="diet-meals">
        <nav className="diet-meals__nav" aria-label="Navegação da dieta">
          <Link to={`/coach/athletes/${athleteId}?tab=dietas`} className="athlete-form__back">
            &larr; Voltar para a ficha
          </Link>
          <Link
            to={`/coach/athletes/${athleteId}/diets/${versionId}`}
            className="diet-meals__summary-link"
          >
            Resumo da dieta
          </Link>
        </nav>

        <header className="diet-meals__header">
          <h1 className="athlete-form__title">
            Refeições da dieta{athlete ? ` — ${athlete.name}` : ""}
          </h1>
          {diet && (
            <div className="diet-meals__badges">
              <span className="diets__ver diets__ver--current">v{diet.version}</span>
              <span>{OBJECTIVE_LABEL[diet.objective]}</span>
              <StatusBadge status={diet.status} />
            </div>
          )}
        </header>

        {loading ? (
          <CardsSkeleton count={3} label="Carregando..." />
        ) : loadFailed || !diet ? (
          <div className="diet-editor__blocked" role="alert">
            <p>Não foi possível carregar a dieta. Tente novamente.</p>
            <ButtonLink to={`/coach/athletes/${athleteId}?tab=dietas`} variant="ghost">
              Voltar para a ficha
            </ButtonLink>
          </div>
        ) : (
          <>
            <ProtocolLineageBar
              lineageTag={`Dieta v${diet.version}`}
              title={athlete ? `Referência clínica — ${athlete.name}` : "Referência clínica"}
              metrics={
                latestAssessment
                  ? [
                      `Peso: ${formatNumber(latestAssessment.measurements.weightKg, " kg")}`,
                      latestAssessment.metrics.getKcal != null
                        ? `GET: ${formatNumber(latestAssessment.metrics.getKcal, " kcal")}`
                        : "GET: —",
                      latestAssessment.metrics.tmbKcal != null
                        ? `TMB: ${formatNumber(latestAssessment.metrics.tmbKcal, " kcal")}`
                        : "TMB: —",
                    ]
                  : ["Sem avaliação física registrada"]
              }
            />

            {isReadOnly && (
              <div className="diet-meals__readonly-alert" role="alert">
                <strong>Modo somente leitura:</strong>{" "}
                {diet.readOnly
                  ? `A versão v${diet.version} está congelada e não pode ser alterada.`
                  : `A versão v${diet.version} está com status "${STATUS_LABEL[diet.status]}".`}{" "}
                Apenas versões em <strong>Rascunho</strong> e não congeladas podem ser modificadas.
              </div>
            )}

            {latestAssessment && (
              <MetabolicPanel
                weightKg={energyBalanceQuery.data?.weightKg ?? latestAssessment.measurements.weightKg}
                heightCm={latestAssessment.measurements.heightCm}
                imc={latestAssessment.metrics.imc}
                tmbKcal={latestTmbKcal}
                bmrEquation={latestAssessment.bmrEquation}
                activityFactor={latestAssessment.activityFactor}
                neatKcal={energyBalanceQuery.data?.neatKcal}
                tefKcal={energyBalanceQuery.data?.tefKcal}
                trainingKcal={energyBalanceQuery.data?.trainingKcal}
                getKcal={latestGetKcal}
                assessmentDate={
                  energyBalanceQuery.data?.basedOnAssessmentDate ?? latestAssessment.assessmentDate
                }
                classification={energyBalanceQuery.data?.classification}
                balanceKcal={energyBalanceQuery.data?.balanceKcal}
              />
            )}

            <section
              className="diet-meals__macros-panel diet-meals__macros-panel--sticky"
              aria-label="Metas e totais"
            >
              <div className="diet-meals__macro-box">
                <h2>Metas prescritas</h2>
                <dl className="diet-meals__macro-grid">
                  <div>
                    <dt>Calorias</dt>
                    <dd>{formatNumber(targetMacros?.calories ?? 0, " kcal")}</dd>
                  </div>
                  <div>
                    <dt>Proteínas</dt>
                    <dd>{formatNumber(targetMacros?.protein ?? 0, " g")}</dd>
                  </div>
                  <div>
                    <dt>Carboidratos</dt>
                    <dd>{formatNumber(targetMacros?.carbohydrates ?? 0, " g")}</dd>
                  </div>
                  <div>
                    <dt>Gorduras</dt>
                    <dd>{formatNumber(targetMacros?.fat ?? 0, " g")}</dd>
                  </div>
                </dl>
              </div>

              <div className="diet-meals__macro-box">
                <h2>Totais das refeições</h2>
                <dl className="diet-meals__macro-grid">
                  <div>
                    <dt>Calorias</dt>
                    <dd>{formatNumber(diet.totals.calories, " kcal")}</dd>
                  </div>
                  <div>
                    <dt>Proteínas</dt>
                    <dd>{formatNumber(diet.totals.protein, " g")}</dd>
                  </div>
                  <div>
                    <dt>Carboidratos</dt>
                    <dd>{formatNumber(diet.totals.carbohydrates, " g")}</dd>
                  </div>
                  <div>
                    <dt>Gorduras</dt>
                    <dd>{formatNumber(diet.totals.fat, " g")}</dd>
                  </div>
                </dl>
                {derivedTotals && (
                  <>
                    <p className="diet-meals__kcal-check">
                      Checagem 4/4/9: {formatNumber(derivedTotals.kcalFromMacros, " kcal")} (
                      {Math.round(derivedTotals.proteinPct)}% P ·{" "}
                      {Math.round(derivedTotals.carbsPct)}% C · {Math.round(derivedTotals.fatPct)}
                      % G)
                    </p>
                    {derivedTotals.hasCalorieInconsistency && (
                      <p className="diet-meals__kcal-warning" role="status">
                        Divergência de {formatNumber(derivedTotals.calorieDeltaPct, "%")} entre
                        calorias informadas e regra 4/4/9.
                      </p>
                    )}
                  </>
                )}
                {targetMacros && targetMacros.calories > 0 && (
                  <div className="diet-meals__progress-wrap">
                    <div className="diet-meals__progress-bar" aria-hidden="true">
                      <div
                        className="diet-meals__progress-fill"
                        style={{
                          width: `${Math.min(
                            100,
                            Math.round((diet.totals.calories / targetMacros.calories) * 100)
                          )}%`,
                        }}
                      />
                    </div>
                    <p className="diet-meals__delta">
                      Saldo restante:{" "}
                      {formatNumber(targetMacros.calories - diet.totals.calories, " kcal")} · P{" "}
                      {formatNumber(targetMacros.protein - diet.totals.protein, "g")} · C{" "}
                      {formatNumber(targetMacros.carbohydrates - diet.totals.carbohydrates, "g")} · G{" "}
                      {formatNumber(targetMacros.fat - diet.totals.fat, "g")}
                    </p>
                  </div>
                )}
              </div>
            </section>

            {(removeMeal.isError || removeMealItem.isError || duplicateMeal.isError) && (
              <p className="athlete-form__error" role="alert">
                Não foi possível concluir a operação na refeição ou item. Tente novamente.
              </p>
            )}

            <DietWarningsPanel
              warnings={backendWarnings}
              macros={diet.totals}
              weightKg={latestWeightKg}
              tmbKcal={latestTmbKcal}
              getKcal={latestGetKcal}
              acknowledged={warningsAcknowledged}
              onAcknowledgeChange={isReadOnly ? undefined : setWarningsAcknowledged}
            />

            {!isReadOnly && (
              <AddMealForm
                nextOrder={sortedMeals.length + 1}
                isSubmitting={addMeal.isPending}
                onAddMeal={async (payload) => {
                  await addMeal.mutateAsync(payload);
                }}
              />
            )}

            <section aria-label="Lista de refeições">
              {sortedMeals.length === 0 ? (
                <div className="diets__empty">
                  <p>Nenhuma refeição cadastrada nesta versão.</p>
                </div>
              ) : (
                sortedMeals.map((meal) => (
                  <MealCard
                    key={meal.id}
                    meal={meal}
                    isReadOnly={isReadOnly}
                    isRemovingMeal={removeMeal.isPending && removeMeal.variables === meal.id}
                    isDuplicatingMeal={
                      duplicateMeal.isPending && duplicateMeal.variables?.mealId === meal.id
                    }
                    isAddingItem={
                      addMealItem.isPending && addMealItem.variables?.mealId === meal.id
                    }
                    removingItemId={
                      removeMealItem.isPending && removeMealItem.variables?.mealId === meal.id
                        ? removeMealItem.variables.itemId
                        : null
                    }
                    updatingItemId={
                      updateMealItem.isPending && updateMealItem.variables?.mealId === meal.id
                        ? updateMealItem.variables.itemId
                        : null
                    }
                    onDuplicateMeal={(mealId) => duplicateMeal.mutate({ mealId })}
                    onRemoveMeal={() => setMealPendingRemoval(meal)}
                    onAddItem={async (mealId, payload) => {
                      await addMealItem.mutateAsync({ mealId, payload });
                    }}
                    onUpdateItem={async (mealId, itemId, payload) => {
                      await updateMealItem.mutateAsync({ mealId, itemId, payload });
                    }}
                    onRemoveItem={(mealId, itemId) => removeMealItem.mutate({ mealId, itemId })}
                  />
                ))
              )}
            </section>

            <Modal
              open={Boolean(mealPendingRemoval)}
              onClose={() => setMealPendingRemoval(null)}
              title="Remover refeição"
            >
              {mealPendingRemoval && (
                <>
                  <p>
                    Tem certeza que deseja remover <strong>{mealPendingRemoval.name}</strong>
                    {mealPendingRemoval.items.length > 0
                      ? ` e seus ${mealPendingRemoval.items.length} ${
                          mealPendingRemoval.items.length === 1 ? "item" : "itens"
                        }`
                      : ""}
                    ? Esta ação não pode ser desfeita.
                  </p>
                  <div className="pc-modal__actions">
                    <Button
                      type="button"
                      variant="ghost"
                      fullWidth={false}
                      onClick={() => setMealPendingRemoval(null)}
                    >
                      Cancelar
                    </Button>
                    <Button
                      type="button"
                      fullWidth={false}
                      loading={removeMeal.isPending}
                      onClick={() => {
                        const targetId = mealPendingRemoval.id;
                        setMealPendingRemoval(null);
                        removeMeal.mutate(targetId);
                      }}
                    >
                      Confirmar remoção
                    </Button>
                  </div>
                </>
              )}
            </Modal>
          </>
        )}
      </div>
    </AppShell>
  );
}

