import { useState } from "react";
import { Button } from "@/components/ui/Button";
import { Column, DataTable } from "@/components/ui/DataTable";
import {
  Microcycle,
  MicrocycleType,
  Periodization,
  SPLIT_MUSCLE_GROUPS,
  SplitMuscleGroup,
  TrainingPlan,
  TrainingSession,
  WeeklySplit,
} from "@/lib/training";
import {
  DAY_OPTIONS,
  MICROCYCLE_OPTIONS,
  SPLIT_MUSCLE_LABELS,
  errorMessage,
} from "./training-constants";

interface PeriodizationSchedulePanelProps {
  periodization: Periodization;
  selectedPlan: TrainingPlan | undefined;
  sessions: TrainingSession[];
  saveSchedulePending: boolean;
  saveScheduleError: unknown;
  generateWeeksPending: boolean;
  generateWeeksError: unknown;
  onSaveSchedule: (payload: {
    microcycles: Microcycle[];
    weeklySplits: WeeklySplit[];
  }) => Promise<void>;
  onGenerateWeeks: (payload?: { fromWeek?: number; toWeek?: number }) => Promise<void>;
}

type WeekScheduleRow = {
  id: string;
  weekNumber: number;
  type: MicrocycleType;
  notes: string;
  sessionsCount: number;
};

function buildInitialMicrocycles(periodization: Periodization): Microcycle[] {
  const totalWeeks = Math.max(periodization.totalWeeks ?? 4, 1);
  const byWeek = new Map((periodization.microcycles ?? []).map((m) => [m.weekNumber, m]));
  return Array.from({ length: totalWeeks }, (_, idx) => {
    const weekNumber = idx + 1;
    const existing = byWeek.get(weekNumber);
    return existing ?? { weekNumber, type: "BASE", notes: null };
  });
}

function buildInitialSplits(periodization: Periodization): WeeklySplit[] {
  const byDay = new Map((periodization.weeklySplits ?? []).map((s) => [s.dayOfWeek, s]));
  return DAY_OPTIONS.map((day) => {
    const dayOfWeek = Number(day.value);
    const existing = byDay.get(dayOfWeek);
    return (
      existing ?? {
        dayOfWeek,
        label: null,
        muscleGroups: [],
        restDay: false,
      }
    );
  });
}

export function PeriodizationSchedulePanel({
  periodization,
  selectedPlan,
  sessions,
  saveSchedulePending,
  saveScheduleError,
  generateWeeksPending,
  generateWeeksError,
  onSaveSchedule,
  onGenerateWeeks,
}: PeriodizationSchedulePanelProps) {
  const [expanded, setExpanded] = useState(false);
  const [microcycles, setMicrocycles] = useState<Microcycle[]>(() =>
    buildInitialMicrocycles(periodization)
  );
  const [weeklySplits, setWeeklySplits] = useState<WeeklySplit[]>(() =>
    buildInitialSplits(periodization)
  );
  const [feedback, setFeedback] = useState<string | null>(null);

  const sessionsByWeek = new Map<number, number>();
  for (const session of sessions) {
    sessionsByWeek.set(session.weekNumber, (sessionsByWeek.get(session.weekNumber) ?? 0) + 1);
  }

  function updateMicrocycle(weekNumber: number, patch: Partial<Microcycle>) {
    setMicrocycles((prev) =>
      prev.map((m) => (m.weekNumber === weekNumber ? { ...m, ...patch } : m))
    );
  }

  function updateSplit(dayOfWeek: number, patch: Partial<WeeklySplit>) {
    setWeeklySplits((prev) =>
      prev.map((s) => (s.dayOfWeek === dayOfWeek ? { ...s, ...patch } : s))
    );
  }

  function toggleSplitMuscle(dayOfWeek: number, group: SplitMuscleGroup) {
    setWeeklySplits((prev) =>
      prev.map((s) => {
        if (s.dayOfWeek !== dayOfWeek) return s;
        const exists = s.muscleGroups.includes(group);
        return {
          ...s,
          muscleGroups: exists
            ? s.muscleGroups.filter((item) => item !== group)
            : [...s.muscleGroups, group],
        };
      })
    );
  }

  async function handleSave() {
    setFeedback(null);
    await onSaveSchedule({ microcycles, weeklySplits });
    setFeedback("Esquema semanal e split muscular salvos.");
  }

  async function handleGenerate() {
    setFeedback(null);
    await onGenerateWeeks();
    setFeedback("Semanas de treino geradas a partir das sessões-template.");
  }

  const weekRows: WeekScheduleRow[] = microcycles.map((m) => ({
    id: `week-${m.weekNumber}`,
    weekNumber: m.weekNumber,
    type: m.type,
    notes: m.notes ?? "",
    sessionsCount: sessionsByWeek.get(m.weekNumber) ?? 0,
  }));

  const weekColumns: Column<WeekScheduleRow>[] = [
    {
      key: "week",
      header: "Semana",
      render: (row) => <span className="training-page__mono">SEM {row.weekNumber}</span>,
    },
    {
      key: "type",
      header: "Microciclo",
      render: (row) => (
        <select
          className="pc-field__input"
          aria-label={`Microciclo semana ${row.weekNumber}`}
          value={row.type}
          onChange={(event) =>
            updateMicrocycle(row.weekNumber, { type: event.target.value as MicrocycleType })
          }
        >
          {MICROCYCLE_OPTIONS.map((opt) => (
            <option key={opt.value} value={opt.value}>
              {opt.label}
            </option>
          ))}
        </select>
      ),
    },
    {
      key: "notes",
      header: "Observações / Faixa alvo",
      render: (row) => (
        <input
          type="text"
          className="pc-field__input"
          aria-label={`Observações semana ${row.weekNumber}`}
          placeholder="Ex.: 3×12–15 reps, RPE 7"
          value={row.notes}
          onChange={(event) =>
            updateMicrocycle(row.weekNumber, { notes: event.target.value || null })
          }
        />
      ),
    },
    {
      key: "sessions",
      header: "Sessões",
      render: (row) => <span className="training-page__mono">{row.sessionsCount}</span>,
    },
  ];

  return (
    <section className="training-page__section" aria-labelledby="schedule-panel-title">
      <div className="training-page__section-heading training-page__section-heading--split">
        <div>
          <p className="training-page__eyebrow">Planejamento estruturado</p>
          <h3 id="schedule-panel-title">Split semanal e microciclos</h3>
        </div>
        <div className="training-page__plan-actions">
          <Button
            type="button"
            variant="ghost"
            fullWidth={false}
            onClick={() => setExpanded((prev) => !prev)}
          >
            {expanded ? "Ocultar planejamento" : "Configurar split e microciclos"}
          </Button>
          {selectedPlan && (
            <Button
              type="button"
              fullWidth={false}
              loading={generateWeeksPending}
              disabled={selectedPlan.status === "FINISHED" || sessions.length === 0}
              onClick={handleGenerate}
            >
              Gerar treinos
            </Button>
          )}
        </div>
      </div>

      {feedback && (
        <p className="training-page__notice training-page__notice--success" role="status">
          {feedback}
        </p>
      )}
      {Boolean(saveScheduleError) && (
        <p className="training-page__alert" role="alert">
          {errorMessage(saveScheduleError, "Não foi possível salvar o esquema da periodização.")}
        </p>
      )}
      {Boolean(generateWeeksError) && (
        <p className="training-page__alert" role="alert">
          {errorMessage(
            generateWeeksError,
            "Não foi possível gerar os treinos semanais a partir do template."
          )}
        </p>
      )}

      {expanded && (
        <div className="training-page__schedule-editor">
          <h4>Esquema por semana ({microcycles.length} semanas)</h4>
          <DataTable
            columns={weekColumns}
            rows={weekRows}
            rowKey={(row) => row.id}
            caption="Esquema semanal de microciclos"
          />

          <h4>Split muscular semanal (dia × grupamentos)</h4>
          <div className="training-page__split-grid">
            {weeklySplits.map((split) => {
              const dayLabel =
                DAY_OPTIONS.find((d) => Number(d.value) === split.dayOfWeek)?.label ??
                `Dia ${split.dayOfWeek}`;
              return (
                <article key={split.dayOfWeek} className="training-page__split-day">
                  <div className="training-page__split-day-head">
                    <strong>{dayLabel}</strong>
                    <label className="training-page__split-rest">
                      <input
                        type="checkbox"
                        checked={split.restDay}
                        onChange={(event) =>
                          updateSplit(split.dayOfWeek, { restDay: event.target.checked })
                        }
                      />
                      Descanso
                    </label>
                  </div>
                  <input
                    type="text"
                    className="pc-field__input"
                    aria-label={`Rótulo de ${dayLabel}`}
                    placeholder="Ex.: Treino A — Superiores"
                    value={split.label ?? ""}
                    onChange={(event) =>
                      updateSplit(split.dayOfWeek, { label: event.target.value || null })
                    }
                  />
                  {!split.restDay && (
                    <div className="training-page__split-muscles" role="group" aria-label={`Grupamentos de ${dayLabel}`}>
                      {SPLIT_MUSCLE_GROUPS.map((group) => {
                        const active = split.muscleGroups.includes(group);
                        return (
                          <button
                            key={group}
                            type="button"
                            aria-pressed={active}
                            className={`training-page__chip ${
                              active ? "training-page__chip--active" : ""
                            }`}
                            onClick={() => toggleSplitMuscle(split.dayOfWeek, group)}
                          >
                            {SPLIT_MUSCLE_LABELS[group]}
                          </button>
                        );
                      })}
                    </div>
                  )}
                </article>
              );
            })}
          </div>

          <div className="training-page__plan-actions">
            <Button
              type="button"
              fullWidth={false}
              loading={saveSchedulePending}
              onClick={handleSave}
            >
              Salvar esquema
            </Button>
          </div>
        </div>
      )}
    </section>
  );
}
