import { FormEvent, useState } from "react";
import { Button } from "@/components/ui/Button";
import { CopySummaryButton } from "@/components/ui/CopySummaryButton";
import { Column, DataTable } from "@/components/ui/DataTable";
import { formatTrainingSummary, type TrainingSummaryLevel } from "@/lib/whatsapp-summary";
import { Field } from "@/components/ui/Field";
import { Modal } from "@/components/ui/Modal";
import { SelectField } from "@/components/ui/SelectField";
import { StatusBadge } from "@/components/ui/StatusBadge";
import {
  Exercise,
  Microcycle,
  Periodization,
  PlanComparison,
  TrainingPlan,
  TrainingSession,
  TrainingStatus,
  WeeklySplit,
} from "@/lib/training";
import { PeriodizationSchedulePanel } from "./PeriodizationSchedulePanel";
import { WeeklyVolumePanel } from "./WeeklyVolumePanel";
import {
  DAY_LABELS,
  DAY_OPTIONS,
  MICROCYCLE_LABELS,
  PLAN_STATUS_ACTION,
  STATUS_NEXT,
  errorMessage,
  formatDate,
} from "./training-constants";

interface PlanOverviewViewProps {
  athleteId: string;
  athleteName?: string;
  periodizationId: string;
  planId: string;
  sessionId: string;
  selectedPeriodization: Periodization | undefined;
  plans: TrainingPlan[];
  selectedPlan: TrainingPlan | undefined;
  previousPlan: TrainingPlan | undefined;
  sessions: TrainingSession[];
  planComparison: PlanComparison | null;
  plansLoading: boolean;
  plansError: boolean;
  createPlanPending: boolean;
  createPlanError: unknown;
  transitionPlanPending: boolean;
  transitionPlanError: unknown;
  createSessionPending: boolean;
  createSessionError: unknown;
  onCreatePlan: (event: FormEvent<HTMLFormElement>) => void;
  onCreateSession: (event: FormEvent<HTMLFormElement>) => void;
  onSelectSession: (id: string) => void;
  onAddExerciseShortcut?: (id: string) => void;
  onOpenVersioning: () => void;
  onOpenComparing: () => void;
  onTransitionPlan: (targetStatus: TrainingStatus) => void;
  exercises?: Exercise[];
  saveSchedulePending?: boolean;
  saveScheduleError?: unknown;
  generateWeeksPending?: boolean;
  generateWeeksError?: unknown;
  replicateWeekPending?: boolean;
  replicateWeekError?: unknown;
  bulkUpdatePending?: boolean;
  bulkUpdateError?: unknown;
  onSaveSchedule?: (payload: {
    microcycles: Microcycle[];
    weeklySplits: WeeklySplit[];
  }) => Promise<void>;
  onGenerateWeeks?: (payload?: { fromWeek?: number; toWeek?: number }) => Promise<void>;
  onReplicateWeek?: (sourceWeek: number, targetWeek: number) => Promise<void>;
  onBulkUpdateWeek?: (payload: {
    weekNumber: number;
    sets?: number | null;
    repsMin?: number | null;
    repsMax?: number | null;
  }) => Promise<void>;
}

type MatrixRow = {
  id: string;
  weekNumber: number;
  microcycleType: Microcycle["type"] | null;
  byDay: Map<number, TrainingSession[]>;
};

const SHORT_DAY_LABELS: Record<number, string> = {
  1: "Seg",
  2: "Ter",
  3: "Qua",
  4: "Qui",
  5: "Sex",
  6: "Sáb",
  7: "Dom",
};

export function PlanOverviewView({
  athleteName,
  selectedPeriodization,
  plans,
  selectedPlan,
  previousPlan,
  sessions,
  sessionId,
  planComparison,
  plansLoading,
  plansError,
  createPlanPending,
  createPlanError,
  transitionPlanPending,
  transitionPlanError,
  createSessionPending,
  createSessionError,
  onCreatePlan,
  onCreateSession,
  onSelectSession,
  onAddExerciseShortcut,
  onOpenVersioning,
  onOpenComparing,
  onTransitionPlan,
  exercises = [],
  saveSchedulePending = false,
  saveScheduleError = null,
  generateWeeksPending = false,
  generateWeeksError = null,
  replicateWeekPending = false,
  replicateWeekError = null,
  bulkUpdatePending = false,
  bulkUpdateError = null,
  onSaveSchedule,
  onGenerateWeeks,
  onReplicateWeek,
  onBulkUpdateWeek,
}: PlanOverviewViewProps) {
  const [pendingTransition, setPendingTransition] = useState<TrainingStatus | null>(null);
  const [viewMode, setViewMode] = useState<"matrix" | "list">("list");
  const [showNewSessionForm, setShowNewSessionForm] = useState(sessions.length === 0);
  const [prefillSlot, setPrefillSlot] = useState<{ weekNumber: number; dayOfWeek: number } | null>(
    null
  );
  const [replicateOpen, setReplicateOpen] = useState(false);
  const [bulkEditOpen, setBulkEditOpen] = useState(false);

  const sessionWeeks = Array.from(new Set(sessions.map((s) => s.weekNumber))).sort((a, b) => a - b);
  const totalWeeks = Math.max(
    selectedPeriodization?.totalWeeks ?? 0,
    sessionWeeks.length ? Math.max(...sessionWeeks) : 0,
    1
  );
  const microcycleByWeek = new Map(
    (selectedPeriodization?.microcycles ?? []).map((m) => [m.weekNumber, m])
  );

  const matrixRows: MatrixRow[] = Array.from({ length: totalWeeks }, (_, idx) => {
    const weekNumber = idx + 1;
    const byDay = new Map<number, TrainingSession[]>();
    for (const session of sessions) {
      if (session.weekNumber !== weekNumber) continue;
      const list = byDay.get(session.dayOfWeek) ?? [];
      list.push(session);
      byDay.set(session.dayOfWeek, list);
    }
    return {
      id: `matrix-week-${weekNumber}`,
      weekNumber,
      microcycleType: microcycleByWeek.get(weekNumber)?.type ?? null,
      byDay,
    };
  });

  const matrixColumns: Column<MatrixRow>[] = [
    {
      key: "week",
      header: "Semana",
      render: (row) => (
        <div className="training-page__matrix-week">
          <span className="training-page__mono">SEM {row.weekNumber}</span>
          {row.microcycleType && (
            <small className="training-page__muted">
              {MICROCYCLE_LABELS[row.microcycleType]}
            </small>
          )}
        </div>
      ),
    },
    ...[1, 2, 3, 4, 5, 6, 7].map((dayOfWeek) => ({
      key: `day-${dayOfWeek}`,
      header: SHORT_DAY_LABELS[dayOfWeek],
      render: (row: MatrixRow) => {
        const daySessions = row.byDay.get(dayOfWeek) ?? [];
        if (daySessions.length === 0) {
          return (
            <button
              type="button"
              className="training-page__matrix-empty"
              onClick={() => {
                setPrefillSlot({ weekNumber: row.weekNumber, dayOfWeek });
                setShowNewSessionForm(true);
              }}
              aria-label={`Criar sessão Semana ${row.weekNumber} ${DAY_LABELS[String(dayOfWeek)]}`}
            >
              + Criar
            </button>
          );
        }
        return (
          <div className="training-page__matrix-cell">
            {daySessions.map((session) => (
              <button
                key={session.id}
                type="button"
                aria-current={session.id === sessionId ? "true" : undefined}
                className={`training-page__matrix-session ${
                  session.id === sessionId ? "training-page__matrix-session--selected" : ""
                }`}
                onClick={() => onSelectSession(session.id)}
              >
                <strong>{session.name}</strong>
                <small>{session.exercises.length} ex.</small>
              </button>
            ))}
          </div>
        );
      },
    })),
  ];

  return (
    <>
      {selectedPeriodization && plans.length === 0 && !plansLoading && !plansError && (
        <form className="training-page__form training-page__form--inline" onSubmit={onCreatePlan}>
          <h3>Criar plano v1</h3>
          <div className="training-page__form-grid">
            <Field name="name" label="Nome do plano" required placeholder="Ex.: Hipertrofia — bloco 1" />
            <Field name="description" label="Descrição do plano" placeholder="Foco e orientação do plano" />
          </div>
          {Boolean(createPlanError) && (
            <p className="training-page__alert" role="alert">
              {errorMessage(createPlanError, "Não foi possível criar o plano.")}
            </p>
          )}
          <Button type="submit" loading={createPlanPending}>Criar plano</Button>
        </form>
      )}

      {selectedPlan && (
        <div className="training-page__plan-summary">
          <div>
            <span className="training-page__mono">VERSÃO {selectedPlan.version}</span>
            <h3>{selectedPlan.name}</h3>
            {selectedPlan.description && <p>{selectedPlan.description}</p>}
          </div>
          <div className="training-page__plan-actions">
            <StatusBadge status={selectedPlan.status} />
            <CopySummaryButton<TrainingSummaryLevel>
              title={`Nota de Entrega — ${selectedPlan.name}`}
              versionTag={
                previousPlan
                  ? `v${previousPlan.version} → v${selectedPlan.version}`
                  : `v${selectedPlan.version}`
              }
              levels={[
                { value: "executive", label: "Executivo" },
                { value: "full", label: "Completo" },
              ]}
              defaultLevel="executive"
              weekOptions={
                sessionWeeks.length > 1
                  ? [
                      { value: "all", label: "Todas as semanas" },
                      ...sessionWeeks.map((week) => ({
                        value: week,
                        label: `Semana ${week}`,
                      })),
                    ]
                  : undefined
              }
              defaultWeek={sessionWeeks.length > 1 ? sessionWeeks[0] : "all"}
              getText={(level, weekNumber) =>
                formatTrainingSummary({
                  plan: selectedPlan,
                  periodization: selectedPeriodization ?? null,
                  sessions,
                  athleteName,
                  weekNumber,
                  level,
                })
              }
              getCardData={(weekNumber) => ({
                kind: "training",
                plan: selectedPlan,
                periodization: selectedPeriodization ?? null,
                sessions,
                athleteName,
                weekNumber,
              })}
            />
            {previousPlan && (
              <Button
                variant="ghost"
                disabled={!planComparison}
                onClick={onOpenComparing}
              >
                Comparar com v{previousPlan.version}
              </Button>
            )}
            <Button
              variant="ghost"
              onClick={onOpenVersioning}
            >
              Criar nova versão
            </Button>
            {STATUS_NEXT[selectedPlan.status] && (
              <Button
                variant="ghost"
                loading={transitionPlanPending}
                onClick={() => setPendingTransition(STATUS_NEXT[selectedPlan.status]!)}
              >
                {PLAN_STATUS_ACTION[STATUS_NEXT[selectedPlan.status]!]}
              </Button>
            )}
          </div>
          {selectedPlan.status === "DRAFT" && (
            <p className="training-page__notice" role="status">
              Rascunho: o atleta ainda não vê esta versão. Envie para revisão e publique para liberar as sessões.
            </p>
          )}
          {selectedPlan.status === "IN_REVIEW" && (
            <p className="training-page__notice" role="status">
              Em revisão: ao publicar, esta passa a ser a versão corrente do atleta. A versão anterior continua no histórico.
            </p>
          )}
          {Boolean(transitionPlanError) && (
            <p className="training-page__alert" role="alert">
              {errorMessage(transitionPlanError, "Não foi possível alterar o status do plano.")}
            </p>
          )}
        </div>
      )}

      {selectedPlan && selectedPeriodization && (
        <>
          {onSaveSchedule && onGenerateWeeks && (
            <PeriodizationSchedulePanel
              key={selectedPeriodization.id}
              periodization={selectedPeriodization}
              selectedPlan={selectedPlan}
              sessions={sessions}
              saveSchedulePending={saveSchedulePending}
              saveScheduleError={saveScheduleError}
              generateWeeksPending={generateWeeksPending}
              generateWeeksError={generateWeeksError}
              onSaveSchedule={onSaveSchedule}
              onGenerateWeeks={onGenerateWeeks}
            />
          )}

          <section className="training-page__section" aria-labelledby="training-sessions-title">
            <div className="training-page__section-heading training-page__section-heading--split">
              <div>
                <p className="training-page__eyebrow">02 / Cronograma</p>
                <h2 id="training-sessions-title">Sessões da periodização</h2>
                <p className="training-page__muted">
                  {formatDate(selectedPeriodization.startDate)} — {formatDate(selectedPeriodization.endDate)}
                </p>
              </div>
              <div className="training-page__plan-actions">
                <Button
                  type="button"
                  variant={viewMode === "matrix" ? "primary" : "ghost"}
                  fullWidth={false}
                  onClick={() => setViewMode("matrix")}
                >
                  Matriz semana × dia
                </Button>
                <Button
                  type="button"
                  variant={viewMode === "list" ? "primary" : "ghost"}
                  fullWidth={false}
                  onClick={() => setViewMode("list")}
                >
                  Lista
                </Button>
                {onReplicateWeek && sessionWeeks.length > 0 && (
                  <Button
                    type="button"
                    variant="ghost"
                    fullWidth={false}
                    onClick={() => setReplicateOpen(true)}
                  >
                    Replicar semana
                  </Button>
                )}
                {onBulkUpdateWeek && sessionWeeks.length > 0 && (
                  <Button
                    type="button"
                    variant="ghost"
                    fullWidth={false}
                    onClick={() => setBulkEditOpen(true)}
                  >
                    Editar em lote
                  </Button>
                )}
              </div>
            </div>

            {sessions.length > 0 && viewMode === "matrix" && (
              <div className="training-page__matrix-wrap">
                <DataTable
                  columns={matrixColumns}
                  rows={matrixRows}
                  rowKey={(row) => row.id}
                  caption="Matriz semana por dia da periodização"
                />
              </div>
            )}

            {sessions.length > 0 && viewMode === "list" && (
              <ol className="training-page__schedule">
              {sessions.map((session) => (
                <li
                  key={session.id}
                  className={
                    session.id === sessionId
                      ? "training-page__schedule-item training-page__schedule-item--selected"
                      : "training-page__schedule-item"
                  }
                >
                  <button
                    type="button"
                    aria-current={session.id === sessionId ? "true" : undefined}
                    className={
                      session.id === sessionId
                        ? "training-page__session training-page__session--selected"
                        : "training-page__session"
                    }
                    onClick={() => onSelectSession(session.id)}
                  >
                    <span className="training-page__week">SEM {session.weekNumber}</span>
                    <span className="training-page__session-name">
                      <strong>{session.name}</strong>
                      <small>
                        {DAY_LABELS[String(session.dayOfWeek)]} · {session.exercises.length} exercícios
                      </small>
                    </span>
                    <StatusBadge status={session.status} />
                  </button>
                  <div className="training-page__schedule-item-actions">
                    <Button
                      type="button"
                      variant="ghost"
                      disabled={session.status === "FINISHED"}
                      onClick={() =>
                        onAddExerciseShortcut
                          ? onAddExerciseShortcut(session.id)
                          : onSelectSession(session.id)
                      }
                      title={
                        session.status === "FINISHED"
                          ? "Sessão finalizada não permite novos exercícios"
                          : "Adicionar exercício a esta sessão"
                      }
                    >
                      + Adicionar exercício
                    </Button>
                  </div>
                </li>
              ))}
            </ol>
          )}
          {sessions.length === 0 && (
            <p className="training-page__muted">Ainda não há sessões nesta versão do plano.</p>
          )}

          <div className="training-page__plan-actions">
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={() => setShowNewSessionForm((prev) => !prev)}
            >
              {showNewSessionForm ? "Ocultar formulário de sessão" : "+ Nova sessão"}
            </Button>
          </div>

          {showNewSessionForm && (
            <form
              key={`new-session-${prefillSlot?.weekNumber ?? "x"}-${prefillSlot?.dayOfWeek ?? "x"}`}
              className="training-page__form training-page__form--inline"
              onSubmit={onCreateSession}
            >
              <h3>Adicionar sessão ao cronograma</h3>
              <div className="training-page__form-grid training-page__form-grid--session">
                <Field name="name" label="Nome da sessão" required placeholder="Ex.: Treino A — superiores" />
                <Field name="description" label="Descrição" placeholder="Foco da sessão" />
                <Field
                  name="weekNumber"
                  label="Semana"
                  type="number"
                  min="1"
                  step="1"
                  defaultValue={prefillSlot?.weekNumber ?? ""}
                  required
                />
                <SelectField
                  name="dayOfWeek"
                  label="Dia"
                  options={DAY_OPTIONS}
                  placeholder="Selecione o dia"
                  defaultValue={prefillSlot ? String(prefillSlot.dayOfWeek) : ""}
                  required
                />
              </div>
              {Boolean(createSessionError) && (
                <p className="training-page__alert" role="alert">
                  {errorMessage(createSessionError, "Não foi possível criar a sessão.")}
                </p>
              )}
              <Button type="submit" loading={createSessionPending}>Adicionar sessão</Button>
            </form>
          )}
        </section>

          <WeeklyVolumePanel sessions={sessions} exercises={exercises} />
        </>
      )}

      {/* Modal Replicar semana (T-121) */}
      {onReplicateWeek && (
        <Modal
          open={replicateOpen}
          title="Replicar semana"
          onClose={() => setReplicateOpen(false)}
        >
          <form
            className="training-page__form"
            onSubmit={async (event) => {
              event.preventDefault();
              const form = new FormData(event.currentTarget);
              const sourceWeek = Number(form.get("sourceWeek"));
              const targetWeek = Number(form.get("targetWeek"));
              if (!sourceWeek || !targetWeek || sourceWeek === targetWeek) return;
              await onReplicateWeek(sourceWeek, targetWeek);
              setReplicateOpen(false);
            }}
          >
            <div className="training-page__form-grid">
              <SelectField
                name="sourceWeek"
                label="Semana de origem"
                options={sessionWeeks.map((w) => ({ value: String(w), label: `Semana ${w}` }))}
                defaultValue={String(sessionWeeks[0] ?? 1)}
                required
              />
              <Field
                name="targetWeek"
                label="Semana de destino"
                type="number"
                min="1"
                step="1"
                defaultValue={(sessionWeeks[sessionWeeks.length - 1] ?? 1) + 1}
                required
              />
            </div>
            {Boolean(replicateWeekError) && (
              <p className="training-page__alert" role="alert">
                {errorMessage(replicateWeekError, "Não foi possível replicar a semana.")}
              </p>
            )}
            <div className="training-page__plan-actions">
              <Button type="button" variant="ghost" onClick={() => setReplicateOpen(false)}>
                Cancelar
              </Button>
              <Button type="submit" loading={replicateWeekPending}>
                Replicar sessões
              </Button>
            </div>
          </form>
        </Modal>
      )}

      {/* Modal Edição em lote de séries/reps (T-121) */}
      {onBulkUpdateWeek && (
        <Modal
          open={bulkEditOpen}
          title="Editar séries e repetições em lote"
          onClose={() => setBulkEditOpen(false)}
        >
          <form
            className="training-page__form"
            onSubmit={async (event) => {
              event.preventDefault();
              const form = new FormData(event.currentTarget);
              const weekNumber = Number(form.get("weekNumber"));
              const rawSets = String(form.get("sets") ?? "").trim();
              const rawRepsMin = String(form.get("repsMin") ?? "").trim();
              const rawRepsMax = String(form.get("repsMax") ?? "").trim();
              await onBulkUpdateWeek({
                weekNumber,
                sets: rawSets !== "" ? Number(rawSets) : null,
                repsMin: rawRepsMin !== "" ? Number(rawRepsMin) : undefined,
                repsMax: rawRepsMax !== "" ? Number(rawRepsMax) : undefined,
              });
              setBulkEditOpen(false);
            }}
          >
            <SelectField
              name="weekNumber"
              label="Semana alvo"
              options={sessionWeeks.map((w) => ({ value: String(w), label: `Semana ${w}` }))}
              defaultValue={String(sessionWeeks[0] ?? 1)}
              required
            />
            <div className="training-page__form-grid">
              <Field name="sets" label="Novas séries (opcional)" type="number" min="1" step="1" />
              <Field name="repsMin" label="Reps mín. (opcional)" type="number" min="1" step="1" />
              <Field name="repsMax" label="Reps máx. (opcional)" type="number" min="1" step="1" />
            </div>
            {Boolean(bulkUpdateError) && (
              <p className="training-page__alert" role="alert">
                {errorMessage(bulkUpdateError, "Não foi possível atualizar em lote.")}
              </p>
            )}
            <div className="training-page__plan-actions">
              <Button type="button" variant="ghost" onClick={() => setBulkEditOpen(false)}>
                Cancelar
              </Button>
              <Button type="submit" loading={bulkUpdatePending}>
                Aplicar na semana
              </Button>
            </div>
          </form>
        </Modal>
      )}

      {selectedPlan && (
        <Modal
          open={Boolean(pendingTransition)}
          onClose={() => setPendingTransition(null)}
          title={
            pendingTransition
              ? PLAN_STATUS_ACTION[pendingTransition]
              : "Confirmar transição do plano"
          }
        >
          {pendingTransition && (
            <div className="training-page__modal-body">
              <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                <StatusBadge status={selectedPlan.status} />
                <span aria-hidden="true">→</span>
                <StatusBadge status={pendingTransition} />
              </div>
              <p>
                {pendingTransition === "ACTIVE"
                  ? `Ao publicar "${selectedPlan.name}" (v${selectedPlan.version}), esta passa a ser a versão corrente visível ao atleta.`
                  : pendingTransition === "FINISHED"
                    ? `Ao finalizar "${selectedPlan.name}" (v${selectedPlan.version}), o plano será arquivado no histórico.`
                    : `Enviar "${selectedPlan.name}" (v${selectedPlan.version}) para revisão antes da publicação?`}
              </p>
              <div className="pc-modal__actions">
                <Button
                  type="button"
                  variant="ghost"
                  fullWidth={false}
                  onClick={() => setPendingTransition(null)}
                >
                  Cancelar
                </Button>
                <Button
                  type="button"
                  fullWidth={false}
                  loading={transitionPlanPending}
                  onClick={() => {
                    onTransitionPlan(pendingTransition);
                    setPendingTransition(null);
                  }}
                >
                  Confirmar
                </Button>
              </div>
            </div>
          )}
        </Modal>
      )}
    </>
  );
}
