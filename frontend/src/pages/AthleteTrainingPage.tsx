import { useState } from "react";
import { getAthleteId } from "@/lib/auth";
import { AthleteShell } from "@/layouts/AthleteShell";
import { StateMessage } from "@/components/ui/StateMessage";
import { CardsSkeleton, Skeleton } from "@/components/ui/Skeleton";
import {
  TrainingPlan,
  TrainingSession,
  currentPlanVersion,
  formatIntensityLabel,
  formatRepsLabel,
  previousPlanVersions,
  useAthleteTrainingSessions,
  useTrainingPlans,
} from "@/lib/training";
import { BLOCK_TYPE_LABELS, TECHNIQUE_LABELS } from "./training/training-constants";
import "./AthleteContent.css";

const DAY_LABELS: Record<number, string> = {
  1: "Segunda-feira",
  2: "Terça-feira",
  3: "Quarta-feira",
  4: "Quinta-feira",
  5: "Sexta-feira",
  6: "Sábado",
  7: "Domingo",
};

function getTrainingErrorMessage(status?: number): string {
  if (status === 401) {
    return "Sua sessão expirou. Entre novamente para consultar seu treino.";
  }
  if (status === 403) {
    return "Você não tem permissão para consultar este conteúdo.";
  }
  return "Não foi possível carregar o treino. Tente novamente mais tarde.";
}

function sessionOrder(a: TrainingSession, b: TrainingSession) {
  return a.weekNumber - b.weekNumber || a.dayOfWeek - b.dayOfWeek || a.name.localeCompare(b.name);
}

export function AthleteTrainingPage() {
  const athleteId = getAthleteId();
  const [selectedDayOverride, setSelectedDayOverride] = useState<number | "all" | null>(null);
  const plansQuery = useTrainingPlans(athleteId ?? "");
  const plan = currentPlanVersion(plansQuery.data ?? []);
  const history = previousPlanVersions(plansQuery.data ?? [], plan);
  const sessionsQuery = useAthleteTrainingSessions(athleteId ?? "", plan?.id ?? "");
  const error = plansQuery.error ?? sessionsQuery.error;
  const status = error && typeof error === "object" && "response" in error
    ? (error as { response?: { status?: number } }).response?.status : undefined;

  const sortedSessions = [...(sessionsQuery.data ?? [])].sort(sessionOrder);
  const availableDays = Array.from(new Set(sortedSessions.map((s) => s.dayOfWeek))).sort(
    (a, b) => a - b
  );
  const jsDay = new Date().getDay();
  const todayDayOfWeek = jsDay === 0 ? 7 : jsDay;
  const selectedDay =
    selectedDayOverride ?? (availableDays.includes(todayDayOfWeek) ? todayDayOfWeek : "all");
  const setSelectedDay = setSelectedDayOverride;
  const visibleSessions =
    selectedDay === "all"
      ? sortedSessions
      : sortedSessions.filter((s) => s.dayOfWeek === selectedDay);

  return (
    <AthleteShell>
      <section className="athlete-content">
        <h1>Meu treino</h1>
        {!athleteId ? (
          <StateMessage kind="error" description="Não foi possível identificar sua conta. Entre novamente." />
        ) : plansQuery.isPending || (plan && sessionsQuery.isPending) ? (
          <CardsSkeleton count={3} label="Carregando seu treino…" />
        ) : error ? (
          <StateMessage
            kind="error"
            description={getTrainingErrorMessage(status)}
            onRetry={
              status !== 401 && status !== 403
                ? () => {
                    void plansQuery.refetch();
                    if (plan) void sessionsQuery.refetch();
                  }
                : undefined
            }
          />
        ) : <>
              {!plan || !sessionsQuery.data?.length ? <p>Ainda não há um treino ativo disponível.</p>
                : <>
                    <article className="athlete-content__card">
                      <p className="athlete-content__eyebrow">
                        Versão corrente · v{plan.version} ·{" "}
                        {plan.status === "ACTIVE"
                          ? "ativa"
                          : plan.status === "SUPERSEDED"
                            ? "substituída"
                            : "finalizada"}
                      </p>
                      <h2>{plan.name}</h2>
                      {plan.description && <p>{plan.description}</p>}
                    </article>
                    {availableDays.length > 1 && (
                      <div className="athlete-content__day-filter" role="group" aria-label="Filtrar por dia da semana">
                        <button
                          type="button"
                          aria-pressed={selectedDay === "all"}
                          className={`athlete-content__day-btn ${selectedDay === "all" ? "athlete-content__day-btn--active" : ""}`}
                          onClick={() => setSelectedDay("all")}
                        >
                          Todos ({sortedSessions.length})
                        </button>
                        {availableDays.map((day) => (
                          <button
                            key={day}
                            type="button"
                            aria-pressed={selectedDay === day}
                            className={`athlete-content__day-btn ${selectedDay === day ? "athlete-content__day-btn--active" : ""}`}
                            onClick={() => setSelectedDay(day)}
                          >
                            {DAY_LABELS[day] ?? `Dia ${day}`}
                            {day === todayDayOfWeek ? " (Hoje)" : ""}
                          </button>
                        ))}
                      </div>
                    )}
                    <div className="athlete-content__sessions">
                      {visibleSessions.map((session) => (
                        <article className="athlete-content__card" key={session.id}>
                          <p className="athlete-content__eyebrow">
                            Semana {session.weekNumber} · {DAY_LABELS[session.dayOfWeek] ?? `Dia ${session.dayOfWeek}`}
                            {session.dayOfWeek === todayDayOfWeek ? " · Hoje" : ""}
                            {session.status === "FINISHED"
                              ? " · concluído"
                              : session.status === "SUPERSEDED"
                                ? " · substituído"
                                : " · ativo"}
                          </p>
                          <h2>{session.name}</h2>
                          {session.description && <p>{session.description}</p>}
                          {session.exercises.length ? <ol className="athlete-content__exercise-list">
                            {[...session.exercises].sort((a, b) => a.orderIndex - b.orderIndex).map((exercise) => {
                              const intensityLabel = formatIntensityLabel(
                                exercise.intensityType,
                                exercise.intensityValue
                              );
                              return (
                                <li key={exercise.id}>
                                  <strong>{exercise.exerciseName}</strong>
                                  <div className="athlete-content__exercise-meta">
                                    <span>{exercise.sets} séries × {formatRepsLabel(exercise)} repetições</span>
                                    {(exercise.load ?? 0) > 0 ? (
                                      <span>Carga: {exercise.load} kg</span>
                                    ) : (
                                      <span>Peso corporal</span>
                                    )}
                                    {intensityLabel && (
                                      <span className="athlete-content__intensity">
                                        Intensidade: {intensityLabel}
                                      </span>
                                    )}
                                    {exercise.tempo && <span>Cadência: {exercise.tempo}</span>}
                                    {exercise.technique && (
                                      <span>Técnica: {TECHNIQUE_LABELS[exercise.technique]}</span>
                                    )}
                                    {exercise.restSeconds > 0 && <span>Descanso: {exercise.restSeconds} s</span>}
                                  </div>
                                  {exercise.notes && <span className="athlete-content__exercise-notes">{exercise.notes}</span>}
                                </li>
                              );
                            })}
                          </ol> : <p>Sem exercícios prescritos nesta sessão.</p>}
                          {(session.activityBlocks ?? []).length > 0 && (
                            <ul className="athlete-content__exercise-list">
                              {(session.activityBlocks ?? []).map((block) => (
                                <li key={block.id}>
                                  <strong>{BLOCK_TYPE_LABELS[block.type]}</strong>
                                  <span>{block.description}</span>
                                  <span>{Math.max(1, Math.round(block.durationSeconds / 60))} min</span>
                                  {block.met != null && <span>{block.met} MET</span>}
                                </li>
                              ))}
                            </ul>
                          )}
                        </article>
                      ))}
                    </div>
                  </>}

              {history.length > 0 && (
                <section className="athlete-content__history" aria-labelledby="athlete-training-history">
                  <div>
                    <h2 id="athlete-training-history">Histórico de versões</h2>
                    <p className="athlete-content__eyebrow">
                      Versões anteriores ficam somente para consulta, como você as recebeu do coach.
                    </p>
                  </div>
                  {history.map((version) => (
                    <AthletePlanHistoryItem
                      key={version.id}
                      athleteId={athleteId}
                      plan={version}
                    />
                  ))}
                </section>
              )}
            </>}
      </section>
    </AthleteShell>
  );
}

/** T-074 — versão anterior do plano, somente leitura, com as sessões que o atleta recebeu. */
function AthletePlanHistoryItem({
  athleteId,
  plan,
}: {
  athleteId: string;
  plan: TrainingPlan;
}) {
  const sessionsQuery = useAthleteTrainingSessions(athleteId, plan.id);
  const sessions = [...(sessionsQuery.data ?? [])].sort(sessionOrder);

  return (
    <details className="athlete-content__history-item">
      <summary>
        <span>
          Versão {plan.version} · {plan.name}
        </span>
        <span className="athlete-content__eyebrow">
          {plan.status === "FINISHED"
            ? "Finalizada"
            : plan.status === "SUPERSEDED"
              ? "Substituída"
              : "Ativa"}
          {sessionsQuery.isPending
            ? " · carregando sessões…"
            : sessionsQuery.isError
              ? " · sessões indisponíveis"
              : ` · ${sessions.length} ${sessions.length === 1 ? "sessão" : "sessões"}`}
        </span>
      </summary>
      <div className="athlete-content__history-body">
        {sessionsQuery.isError ? (
          <p role="alert">Não foi possível carregar as sessões desta versão.</p>
        ) : sessionsQuery.isPending ? (
          <div role="status" aria-busy="true" style={{ display: "grid", gap: "var(--space-2)" }}>
            <span className="sr-only">Carregando sessões…</span>
            <Skeleton height={18} width="45%" />
            <Skeleton height={40} />
          </div>
        ) : sessions.length === 0 ? (
          <p>
            {plan.status === "FINISHED"
              ? "Nenhuma sessão registrada nesta versão finalizada."
              : plan.status === "SUPERSEDED"
                ? "Nenhuma sessão registrada nesta versão substituída."
                : "Nenhuma sessão liberada nesta versão."}
          </p>
        ) : (
          sessions.map((session) => (
            <article className="athlete-content__history-session" key={session.id}>
              <p className="athlete-content__eyebrow">
                Semana {session.weekNumber} · {DAY_LABELS[session.dayOfWeek] ?? `Dia ${session.dayOfWeek}`}
              </p>
              <strong>{session.name}</strong>
              {session.description && <p>{session.description}</p>}
              {session.exercises.length > 0 && (
                <ul className="athlete-content__history-exercises">
                  {[...session.exercises]
                    .sort((a, b) => a.orderIndex - b.orderIndex)
                    .map((exercise) => {
                      const intensityLabel = formatIntensityLabel(
                        exercise.intensityType,
                        exercise.intensityValue
                      );
                      return (
                        <li key={exercise.id}>
                          {exercise.exerciseName} · {exercise.sets}×
                          {formatRepsLabel(exercise)}
                          {(exercise.load ?? 0) > 0 ? ` · ${exercise.load} kg` : " · Peso corporal"}
                          {exercise.tempo ? ` · cadência ${exercise.tempo}` : ""}
                          {exercise.technique ? ` · ${TECHNIQUE_LABELS[exercise.technique]}` : ""}
                          {intensityLabel ? (
                            <>
                              {" · "}
                              <span className="athlete-content__intensity">
                                {intensityLabel}
                              </span>
                            </>
                          ) : null}
                        </li>
                      );
                    })}
                </ul>
              )}
            </article>
          ))
        )}
      </div>
    </details>
  );
}
