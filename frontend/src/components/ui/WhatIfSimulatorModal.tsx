import { useMemo, useState } from "react";
import { Button } from "@/components/ui/Button";
import { Field } from "@/components/ui/Field";
import { Modal } from "@/components/ui/Modal";
import { useAnimatedNumber } from "@/lib/useAnimatedNumber";
import {
  WHAT_IF_PRESETS,
  buildPrefill,
  compareWithCurrentDiet,
  initialScenario,
  simulateEnergy,
  type CurrentDietComparison,
  type SimulationBaseline,
  type SimulationScenario,
  type WhatIfPrefill,
} from "@/lib/energy-simulation";
import "./WhatIfSimulatorModal.css";

type WhatIfSimulatorModalProps = {
  open: boolean;
  onClose: () => void;
  baseline: SimulationBaseline;
  /** Macros da versão atual da dieta (null quando o atleta ainda não tem dieta). */
  currentDiet: CurrentDietComparison | null;
  /** Balanço atual (dieta atual − GET integrado), quando conhecido. */
  currentBalanceKcal: number | null;
  /** Peso da avaliação vigente. */
  weightKg: number;
  /** Texto do CTA final ("Usar na nova versão de Dieta" por padrão). */
  useLabel?: string;
  onUse: (prefill: WhatIfPrefill) => void;
};

const fmt = (value: number, digits = 0) =>
  value.toLocaleString("pt-BR", { maximumFractionDigits: digits });

function signed(value: number, digits = 0): string {
  const rounded = Number(value.toFixed(digits));
  if (rounded === 0) return fmt(0, digits);
  return `${rounded > 0 ? "+" : "−"}${fmt(Math.abs(rounded), digits)}`;
}

function toneFor(value: number): "up" | "down" | "flat" {
  const rounded = Math.round(value);
  if (rounded > 0) return "up";
  if (rounded < 0) return "down";
  return "flat";
}

/** Campo numérico que aceita digitação parcial ("0,") sem brigar com o estado. */
function NumField({
  id,
  label,
  value,
  step,
  min,
  hint,
  onChange,
}: {
  id: string;
  label: string;
  value: number;
  step: number;
  min?: number;
  hint?: string;
  onChange: (next: number) => void;
}) {
  const [text, setText] = useState(String(value));
  return (
    <Field
      id={id}
      label={label}
      type="number"
      inputMode="decimal"
      step={step}
      min={min}
      hint={hint}
      value={text}
      onChange={(event) => {
        setText(event.target.value);
        const parsed = Number(event.target.value);
        if (event.target.value !== "" && Number.isFinite(parsed)) {
          onChange(parsed);
        }
      }}
    />
  );
}

function Workbench({
  baseline,
  currentDiet,
  currentBalanceKcal,
  weightKg,
  useLabel,
  onClose,
  onUse,
}: Omit<WhatIfSimulatorModalProps, "open">) {
  const presetContext = useMemo(() => {
    const kg = weightKg > 0 ? weightKg : baseline.weightKg;
    return {
      weightKg: kg,
      currentCalories: currentDiet?.calories ?? null,
      proteinGPerKg: currentDiet && kg > 0 ? Number((currentDiet.protein / kg).toFixed(1)) : 2,
      fatGPerKg: currentDiet && kg > 0 ? Number((currentDiet.fat / kg).toFixed(1)) : 0.8,
    };
  }, [baseline.weightKg, currentDiet, weightKg]);

  const [scenario, setScenario] = useState<SimulationScenario>(() =>
    initialScenario(presetContext)
  );
  // Incrementar a "geração" remonta os campos para refletir o preset aplicado.
  const [generation, setGeneration] = useState(0);
  const [activePreset, setActivePreset] = useState<string | null>(null);

  const result = useMemo(() => simulateEnergy(baseline, scenario), [baseline, scenario]);
  const delta = compareWithCurrentDiet(result, currentDiet, currentBalanceKcal);
  const animatedGet = useAnimatedNumber(Math.round(result.simulatedGetKcal));

  const balanceTone = toneFor(result.balanceKcal);
  const weeklyTone = toneFor(result.estimatedWeeklyDeltaKg * 10);
  const nutritionMode = scenario.nutrition.mode;

  function patch(next: Partial<SimulationScenario>) {
    setActivePreset(null);
    setScenario((prev) => ({ ...prev, ...next }));
  }

  function applyPreset(id: string) {
    const preset = WHAT_IF_PRESETS.find((item) => item.id === id);
    if (!preset) return;
    setScenario(preset.build(presetContext));
    setActivePreset(id);
    setGeneration((value) => value + 1);
  }

  function switchMode(mode: "balance" | "calories") {
    if (mode === nutritionMode) return;
    setActivePreset(null);
    setScenario((prev) => ({
      ...prev,
      nutrition:
        mode === "calories"
          ? { mode: "calories", targetCalories: result.macros.calories }
          : { mode: "balance", balancePercent: Number(result.balancePercent.toFixed(1)) },
    }));
    setGeneration((value) => value + 1);
  }

  const macroBar = [
    { key: "protein", label: "Proteína", pct: result.macros.proteinPct },
    { key: "carbs", label: "Carboidrato", pct: result.macros.carbsPct },
    { key: "fat", label: "Gordura", pct: result.macros.fatPct },
  ];

  return (
    <div className="pc-whatif">
      <p className="pc-whatif__ephemeral" role="note">
        <strong>Simulação efêmera.</strong> Nada é salvo nem auditado até você
        criar a nova versão da dieta — a decisão continua sendo do coach.
      </p>

      <div className="pc-whatif__layout">
        <section className="pc-whatif__controls" aria-label="Variáveis do cenário">
          <div className="pc-whatif__presets" role="group" aria-label="Cenários rápidos">
            {WHAT_IF_PRESETS.map((preset) => (
              <button
                key={preset.id}
                type="button"
                className={
                  "pc-whatif__preset" +
                  (activePreset === preset.id ? " pc-whatif__preset--active" : "")
                }
                aria-pressed={activePreset === preset.id}
                onClick={() => applyPreset(preset.id)}
              >
                <span className="pc-whatif__preset-label">{preset.label}</span>
                <span className="pc-whatif__preset-hint">{preset.hint}</span>
              </button>
            ))}
          </div>

          <fieldset className="pc-whatif__group" key={`cardio-${generation}`}>
            <legend>Treino — cardio simulado</legend>
            <div className="pc-whatif__row pc-whatif__row--3">
              <NumField
                id="whatif-sessions"
                label="Sessões/sem"
                step={1}
                min={0}
                value={scenario.cardio.sessionsPerWeek}
                onChange={(sessionsPerWeek) =>
                  patch({ cardio: { ...scenario.cardio, sessionsPerWeek } })
                }
              />
              <NumField
                id="whatif-minutes"
                label="Min/sessão"
                step={5}
                min={0}
                value={scenario.cardio.minutesPerSession}
                onChange={(minutesPerSession) =>
                  patch({ cardio: { ...scenario.cardio, minutesPerSession } })
                }
              />
              <NumField
                id="whatif-met"
                label="MET"
                step={0.5}
                min={1}
                value={scenario.cardio.met}
                onChange={(met) => patch({ cardio: { ...scenario.cardio, met } })}
              />
            </div>
          </fieldset>

          <fieldset className="pc-whatif__group" key={`nutrition-${generation}`}>
            <legend>Nutrição — meta</legend>
            <div className="pc-whatif__segmented" role="group" aria-label="Estratégia da meta calórica">
              <button
                type="button"
                aria-pressed={nutritionMode === "balance"}
                className={nutritionMode === "balance" ? "is-active" : undefined}
                onClick={() => switchMode("balance")}
              >
                % do GET simulado
              </button>
              <button
                type="button"
                aria-pressed={nutritionMode === "calories"}
                className={nutritionMode === "calories" ? "is-active" : undefined}
                onClick={() => switchMode("calories")}
              >
                Calorias fixas
              </button>
            </div>
            {scenario.nutrition.mode === "balance" ? (
              <NumField
                id="whatif-balance"
                label="Balanço vs GET (%)"
                step={1}
                value={scenario.nutrition.balancePercent}
                hint="Negativo = déficit · positivo = superávit"
                onChange={(balancePercent) =>
                  patch({ nutrition: { mode: "balance", balancePercent } })
                }
              />
            ) : (
              <NumField
                id="whatif-calories"
                label="Calorias-alvo (kcal)"
                step={50}
                min={0}
                value={scenario.nutrition.targetCalories}
                onChange={(targetCalories) =>
                  patch({ nutrition: { mode: "calories", targetCalories } })
                }
              />
            )}
            <div className="pc-whatif__row pc-whatif__row--3">
              <NumField
                id="whatif-protein"
                label="Proteína (g/kg)"
                step={0.1}
                min={0}
                value={scenario.proteinGPerKg}
                onChange={(proteinGPerKg) => patch({ proteinGPerKg })}
              />
              <NumField
                id="whatif-fat"
                label="Gordura (g/kg)"
                step={0.1}
                min={0}
                value={scenario.fatGPerKg}
                onChange={(fatGPerKg) => patch({ fatGPerKg })}
              />
              <NumField
                id="whatif-weight"
                label="Peso (kg)"
                step={0.1}
                min={1}
                value={scenario.weightKg}
                onChange={(weight) => patch({ weightKg: weight })}
              />
            </div>
          </fieldset>
        </section>

        <section className="pc-whatif__result" aria-label="Resultado da simulação" aria-live="polite">
          <div className="pc-whatif__hero">
            <div className="pc-whatif__hero-main">
              <span className="pc-whatif__eyebrow">GET integrado simulado</span>
              <strong className="pc-whatif__hero-value">
                {fmt(animatedGet)}
                <small> kcal/dia</small>
              </strong>
              <span className="pc-whatif__hero-sub">
                {Math.round(result.simulatedTrainingDeltaKcal) !== 0
                  ? `${signed(result.simulatedTrainingDeltaKcal)} kcal/dia de cardio simulado`
                  : "Sem cardio extra no cenário"}
                {" · "}
                atual {fmt(result.baselineGetKcal)} kcal
              </span>
            </div>
            <div className="pc-whatif__hero-side">
              <span className="pc-whatif__eyebrow">Balanço</span>
              <strong className={`pc-whatif__metric pc-whatif__metric--${balanceTone}`}>
                {signed(result.balanceKcal)} kcal
              </strong>
              <span className="pc-whatif__hero-sub">
                {signed(result.balancePercent, 1)}% do GET
              </span>
            </div>
            <div className="pc-whatif__hero-side">
              <span className="pc-whatif__eyebrow">Tendência teórica</span>
              <strong className={`pc-whatif__metric pc-whatif__metric--${weeklyTone}`}>
                {signed(result.estimatedWeeklyDeltaKg, 2)} kg/sem
              </strong>
              <span className="pc-whatif__hero-sub">~7.700 kcal/kg</span>
            </div>
          </div>

          <div
            className="pc-whatif__bar"
            role="img"
            aria-label={`Distribuição calórica: proteína ${fmt(result.macros.proteinPct)}%, carboidrato ${fmt(result.macros.carbsPct)}%, gordura ${fmt(result.macros.fatPct)}%`}
          >
            {macroBar.map((segment) => (
              <span
                key={segment.key}
                className={`pc-whatif__bar-seg pc-whatif__bar-seg--${segment.key}`}
                style={{ width: `${Math.max(0, segment.pct)}%` }}
              />
            ))}
          </div>
          <ul className="pc-whatif__legend" aria-hidden="true">
            {macroBar.map((segment) => (
              <li key={segment.key}>
                <i className={`pc-whatif__dot pc-whatif__dot--${segment.key}`} />
                {segment.label} {fmt(segment.pct)}%
              </li>
            ))}
          </ul>

          <table className="pc-whatif__table">
            <caption className="sr-only">Comparativo entre a dieta atual e o cenário simulado</caption>
            <thead>
              <tr>
                <th scope="col">Meta diária</th>
                <th scope="col">Atual</th>
                <th scope="col">Simulado</th>
                <th scope="col">Δ</th>
              </tr>
            </thead>
            <tbody>
              {(
                [
                  ["Calorias", currentDiet?.calories, result.macros.calories, delta?.calories, " kcal"],
                  ["Proteína", currentDiet?.protein, result.macros.protein, delta?.protein, " g"],
                  ["Carboidrato", currentDiet?.carbohydrates, result.macros.carbohydrates, delta?.carbohydrates, " g"],
                  ["Gordura", currentDiet?.fat, result.macros.fat, delta?.fat, " g"],
                ] as const
              ).map(([label, current, simulated, change, unit]) => (
                <tr key={label}>
                  <th scope="row">{label}</th>
                  <td>{current === undefined ? "—" : `${fmt(current)}${unit}`}</td>
                  <td>
                    <strong>{`${fmt(simulated)}${unit}`}</strong>
                  </td>
                  <td>
                    {change === undefined ? (
                      "—"
                    ) : (
                      <span className={`pc-whatif__delta pc-whatif__delta--${toneFor(change)}`}>
                        {signed(change)}
                      </span>
                    )}
                  </td>
                </tr>
              ))}
              <tr>
                <th scope="row">Balanço vs GET</th>
                <td>
                  {currentBalanceKcal === null ? "—" : `${signed(currentBalanceKcal)} kcal`}
                </td>
                <td>
                  <strong>{`${signed(result.balanceKcal)} kcal`}</strong>
                </td>
                <td>
                  {delta?.balanceKcal == null ? (
                    "—"
                  ) : (
                    <span className={`pc-whatif__delta pc-whatif__delta--${toneFor(delta.balanceKcal)}`}>
                      {signed(delta.balanceKcal)}
                    </span>
                  )}
                </td>
              </tr>
            </tbody>
          </table>
          {!currentDiet && (
            <p className="pc-whatif__note">
              O atleta ainda não tem dieta: a comparação com a versão atual fica
              indisponível e o cenário vira a <strong>v1</strong>.
            </p>
          )}

          {result.warnings.length > 0 && (
            <ul className="pc-whatif__warnings" aria-label="Avisos nutricionais do cenário">
              {result.warnings.map((warning) => (
                <li
                  key={warning.code}
                  className={`pc-whatif__warning pc-whatif__warning--${warning.severity.toLowerCase()}`}
                >
                  {warning.message}
                </li>
              ))}
            </ul>
          )}

          <p className="pc-whatif__disclaimer">
            Estimativa consultiva calculada a partir do balanço energético
            oficial (TMB, NEAT, TEF e treino atuais) somado ao cardio
            hipotético em METs líquidos. A projeção de peso é teórica e não
            considera adaptação fisiológica.
          </p>
        </section>
      </div>

      <div className="pc-modal__actions">
        <Button type="button" variant="ghost" fullWidth={false} onClick={onClose}>
          Cancelar
        </Button>
        <Button
          type="button"
          fullWidth={false}
          onClick={() => onUse(buildPrefill(result, scenario, currentDiet))}
        >
          {useLabel ?? "Usar na nova versão de Dieta"}
        </Button>
      </div>
    </div>
  );
}

export function WhatIfSimulatorModal({ open, ...rest }: WhatIfSimulatorModalProps) {
  return (
    <Modal
      open={open}
      title="Simular ajuste (What-If)"
      onClose={rest.onClose}
      className="pc-whatif-modal"
    >
      <Workbench {...rest} />
    </Modal>
  );
}
