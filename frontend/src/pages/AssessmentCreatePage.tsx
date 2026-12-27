import { useForm, useWatch } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useNavigate, useParams, Link } from "react-router-dom";
import { AppShell } from "@/layouts/AppShell";
import { COACH_NAV } from "@/lib/coach-nav";
import { Field } from "@/components/ui/Field";
import { SelectField } from "@/components/ui/SelectField";
import { Button } from "@/components/ui/Button";
import { MetabolicPanel } from "@/components/ui/MetabolicPanel";
import { ProtocolLineageBar } from "@/components/ui/ProtocolLineageBar";
import { FormSkeleton } from "@/components/ui/Skeleton";
import {
  buildAthleteJourneyLinks,
  buildClinicalMetrics,
  findLatestAssessment,
} from "@/lib/clinical-context";
import { StateMessage } from "@/components/ui/StateMessage";
import { useAthlete } from "@/lib/athletes";
import { useEnergyBalance } from "@/lib/diets";
import {
  ACTIVITY_FACTOR_PRESETS,
  BMR_EQUATION_LABEL,
  estimateBmrPreview,
  useAssessments,
  useCreateAssessment,
  type BmrEquation,
} from "@/lib/assessments";
import "./AthleteForm.css";

// T-027 — Registro de avaliação física (US-007). Persona: Coach.
// assessmentDate é obrigatória e não dá pra salvar sem ela (critérios 1 e 2).
// Este form só CRIA registros: avaliações nunca são sobrescritas (US-008).
// Campos opcionais vazios vão como undefined, alinhado ao BodyMeasurements
// do domínio (T-049). Altura vem pré-preenchida da ficha do atleta.

const optionalMeasure = z.preprocess(
  (v) => (v === "" || v === null || v === undefined ? undefined : v),
  z.coerce
    .number({ error: "Valor inválido" })
    .positive("Deve ser positivo")
    .optional()
);

const schema = z.object({
  assessmentDate: z.string().min(1, "Informe a data da avaliação"),
  weightKg: z.coerce
    .number({ error: "Peso inválido" })
    .positive("Peso deve ser positivo"),
  heightCm: z.coerce
    .number({ error: "Altura inválida" })
    .positive("Altura deve ser positiva"),
  bodyFatPercentage: optionalMeasure,
  muscleMassKg: optionalMeasure,
  waistCm: optionalMeasure,
  hipCm: optionalMeasure,
  bmrEquation: z
    .enum(["HARRIS_BENEDICT", "MIFFLIN_ST_JEOR", "KATCH_MCARDLE"])
    .default("HARRIS_BENEDICT"),
  activityFactor: z.coerce
    .number({ error: "Fator inválido" })
    .min(1.0, "Fator de atividade deve ser >= 1,0")
    .default(1.2),
});
type FormInput = z.input<typeof schema>;
type FormValues = z.output<typeof schema>;

function computeAgeYears(birthDate: string | undefined, refDate: string | undefined): number {
  if (!birthDate) return 30;
  const birth = new Date(birthDate);
  const ref = refDate ? new Date(refDate) : new Date();
  if (Number.isNaN(birth.getTime()) || Number.isNaN(ref.getTime())) return 30;
  let age = ref.getFullYear() - birth.getFullYear();
  const monthDiff = ref.getMonth() - birth.getMonth();
  if (monthDiff < 0 || (monthDiff === 0 && ref.getDate() < birth.getDate())) {
    age -= 1;
  }
  return Math.max(age, 15);
}

function todayLocal(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function AssessmentCreatePage() {
  const { id: athleteId = "" } = useParams();
  const navigate = useNavigate();
  const { data: athlete, isLoading } = useAthlete(athleteId);
  const { data: assessments } = useAssessments(athleteId);
  const energyBalanceQuery = useEnergyBalance(athleteId);
  const createMutation = useCreateAssessment(athleteId);
  const {
    register,
    handleSubmit,
    control,
    setValue,
    setError,
    formState: { errors },
  } = useForm<FormInput, unknown, FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      bmrEquation: "HARRIS_BENEDICT",
      activityFactor: 1.2,
    },
  });

  const latestAssessment = findLatestAssessment(assessments);

  const [
    rawWeight,
    rawHeight,
    rawBodyFat,
    rawDate,
    rawEquation,
    rawActivityFactor,
  ] = useWatch({
    control,
    name: [
      "weightKg",
      "heightCm",
      "bodyFatPercentage",
      "assessmentDate",
      "bmrEquation",
      "activityFactor",
    ],
  });

  const liveWeight = Number(rawWeight);
  const liveHeight = Number(rawHeight);
  const liveBodyFat =
    rawBodyFat !== undefined && rawBodyFat !== "" && rawBodyFat !== null
      ? Number(rawBodyFat)
      : null;
  const liveEquation = (rawEquation as BmrEquation | undefined) ?? "HARRIS_BENEDICT";
  const liveActivityFactor =
    Number.isFinite(Number(rawActivityFactor)) && Number(rawActivityFactor) >= 1
      ? Number(rawActivityFactor)
      : 1.2;

  const liveBmi =
    Number.isFinite(liveWeight) && liveWeight > 0 && Number.isFinite(liveHeight) && liveHeight > 0
      ? Number((liveWeight / Math.pow(liveHeight / 100, 2)).toFixed(1))
      : null;

  const liveTmb = estimateBmrPreview({
    weightKg: liveWeight,
    heightCm: liveHeight,
    ageYears: computeAgeYears(athlete?.birthDate, rawDate),
    sex: athlete?.sex ?? "MALE",
    bodyFatPercentage: liveBodyFat,
    bmrEquation: liveEquation,
  });
  const liveGet = liveTmb !== null ? Math.round(liveTmb * liveActivityFactor) : null;
  const katchMissingBf =
    liveEquation === "KATCH_MCARDLE" &&
    (liveBodyFat === null || !Number.isFinite(liveBodyFat) || liveBodyFat <= 0);

  async function onSubmit(values: FormValues) {
    try {
      await createMutation.mutateAsync({
        assessmentDate: values.assessmentDate,
        measurements: {
          weightKg: values.weightKg,
          heightCm: values.heightCm,
          bodyFatPercentage: values.bodyFatPercentage,
          muscleMassKg: values.muscleMassKg,
          waistCm: values.waistCm,
          hipCm: values.hipCm,
        },
        bmrEquation: values.bmrEquation,
        activityFactor: values.activityFactor,
      });
      navigate(`/coach/athletes/${athleteId}`, {
        state: { assessmentCreated: true },
      });
    } catch {
      setError("root", {
        message: "Não foi possível registrar a avaliação. Tente novamente.",
      });
    }
  }

  return (
    <AppShell navItems={COACH_NAV}>
      <div className="athlete-form">
        <Link to={`/coach/athletes/${athleteId}`} className="athlete-form__back">
          &larr; Voltar para a ficha
        </Link>
        <h1 className="athlete-form__title">
          Nova avaliação{athlete ? ` — ${athlete.name}` : ""}
        </h1>

        {athlete && (
          <ProtocolLineageBar
            title={athlete.name}
            lineageTag={latestAssessment ? `Última: ${latestAssessment.assessmentDate}` : "Primeira avaliação"}
            metrics={buildClinicalMetrics(
              latestAssessment,
              energyBalanceQuery.data,
              liveBmi != null
                ? [`IMC previsto: ${liveBmi.toLocaleString("pt-BR", { maximumFractionDigits: 1 })}`]
                : undefined
            )}
            journeyLinks={buildAthleteJourneyLinks(athlete.id, "avaliacoes")}
          />
        )}

        {isLoading ? (
          <FormSkeleton fields={5} label="Carregando atleta..." />
        ) : (
          <form
            className="athlete-form__form"
            onSubmit={handleSubmit(onSubmit)}
            noValidate
            key={athlete?.id ?? "new"}
          >
            <Field
              label="Data da avaliação"
              type="date"
              error={errors.assessmentDate?.message}
              {...register("assessmentDate", { value: todayLocal() })}
            />
            <div className="athlete-form__row">
              <Field
                label="Peso (kg)"
                type="number"
                inputMode="decimal"
                step="0.1"
                error={errors.weightKg?.message}
                {...register("weightKg")}
              />
              <Field
                label="Altura (cm)"
                type="number"
                inputMode="decimal"
                step="0.1"
                error={errors.heightCm?.message}
                {...register("heightCm", { value: athlete?.heightCm })}
              />
            </div>
            <div className="athlete-form__row">
              <Field
                label="% de gordura (opcional)"
                type="number"
                inputMode="decimal"
                step="0.1"
                error={errors.bodyFatPercentage?.message}
                {...register("bodyFatPercentage")}
              />
              <Field
                label="Massa muscular kg (opcional)"
                type="number"
                inputMode="decimal"
                step="0.1"
                error={errors.muscleMassKg?.message}
                {...register("muscleMassKg")}
              />
            </div>
            <div className="athlete-form__row">
              <Field
                label="Cintura cm (opcional)"
                type="number"
                inputMode="decimal"
                step="0.1"
                error={errors.waistCm?.message}
                {...register("waistCm")}
              />
              <Field
                label="Quadril cm (opcional)"
                type="number"
                inputMode="decimal"
                step="0.1"
                error={errors.hipCm?.message}
                {...register("hipCm")}
              />
            </div>

            <div className="athlete-form__row">
              <SelectField
                label="Equação de TMB"
                error={errors.bmrEquation?.message}
                options={(Object.keys(BMR_EQUATION_LABEL) as BmrEquation[]).map((eq) => ({
                  value: eq,
                  label: BMR_EQUATION_LABEL[eq],
                }))}
                {...register("bmrEquation")}
              />
              <Field
                label="Fator de atividade (NEAT)"
                type="number"
                inputMode="decimal"
                step="0.025"
                min="1.0"
                error={errors.activityFactor?.message}
                {...register("activityFactor")}
              />
            </div>

            <div
              role="group"
              aria-label="Presets de fator de atividade"
              style={{ display: "flex", gap: "var(--space-2)", flexWrap: "wrap" }}
            >
              {ACTIVITY_FACTOR_PRESETS.map((preset) => (
                <Button
                  key={preset.value}
                  type="button"
                  variant="ghost"
                  onClick={() =>
                    setValue("activityFactor", preset.value, {
                      shouldDirty: true,
                      shouldValidate: true,
                    })
                  }
                >
                  {preset.label}
                </Button>
              ))}
            </div>

            {katchMissingBf && (
              <StateMessage
                kind="warning"
                description="Katch-McArdle requer % de gordura corporal; informe o % de gordura ou escolha Harris-Benedict / Mifflin-St Jeor."
              />
            )}

            {liveGet !== null && (
              <MetabolicPanel
                title="Prévia de cálculos metabólicos"
                weightKg={liveWeight}
                heightCm={liveHeight}
                imc={liveBmi}
                tmbKcal={liveTmb}
                bmrEquation={liveEquation}
                activityFactor={liveActivityFactor}
                getKcal={liveGet}
                defaultExpanded
              />
            )}

            {errors.root && (
              <p className="athlete-form__error" role="alert">
                {errors.root.message}
              </p>
            )}

            <div className="athlete-form__actions">
              <Button type="submit" loading={createMutation.isPending}>
                Registrar avaliação
              </Button>
            </div>
          </form>
        )}
      </div>
    </AppShell>
  );
}
