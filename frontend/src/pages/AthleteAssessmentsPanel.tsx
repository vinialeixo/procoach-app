import { useState } from "react";
import {
  Area,
  AreaChart,
  CartesianGrid,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { DataTable, Column } from "@/components/ui/DataTable";
import { Button } from "@/components/ui/Button";
import { ButtonLink } from "@/components/ui/ButtonLink";
import { Icon } from "@/components/ui/Icon";
import { CopySummaryButton } from "@/components/ui/CopySummaryButton";
import { MetabolicPanel } from "@/components/ui/MetabolicPanel";
import {
  formatAssessmentComparisonSummary,
  type AssessmentSummaryLevel,
} from "@/lib/whatsapp-summary";
import { StateMessage } from "@/components/ui/StateMessage";
import { CardsSkeleton } from "@/components/ui/Skeleton";
import { Assessment, useAssessments } from "@/lib/assessments";
import {
  buildProtocolMilestones,
  computeBodyPartitioning,
  type ProtocolMilestone,
} from "@/lib/body-partitioning";
import { useCurrentAthleteDiet, useDiets, useEnergyBalance } from "@/lib/diets";
import { useTrainingPlans } from "@/lib/training";
import "./AthleteAssessments.css";

// T-027 — Painel "Avaliações" da ficha do atleta (US-007/008/009/010).
// Persona: Coach. Lista cronológica + gráfico de evolução (Recharts,
// restilizado com os tokens) + comparação lado a lado de 2+ avaliações com
// destaque nas diferenças (US-009), reaproveitando o DataTable. Métricas
// calculadas (IMC/TMB/GET/evolução) vêm prontas da API (ver lib/assessments).

type ChartMetric = {
  key: string;
  label: string;
  get: (a: Assessment) => number | null;
};

const CHART_METRICS: ChartMetric[] = [
  { key: "weightKg", label: "Peso (kg)", get: (a) => a.measurements.weightKg },
  {
    key: "bodyFatPercentage",
    label: "% de gordura",
    get: (a) => a.measurements.bodyFatPercentage,
  },
  {
    key: "muscleMassKg",
    label: "Massa muscular (kg)",
    get: (a) => a.measurements.muscleMassKg,
  },
];

// assessmentDate é date-only (yyyy-mm-dd): formatar na mão, sem new Date(),
// para não deslocar o dia por fuso horário.
function formatDate(iso: string): string {
  const [y, m, d] = iso.split("-");
  return `${d}/${m}/${y}`;
}

function formatShortDate(iso: string): string {
  const [y, m, d] = iso.split("-");
  return `${d}/${m}/${y.slice(2)}`;
}

function formatNumber(value: number | null, suffix = "", decimals = 1): string {
  if (value === null) return "—";
  return `${value.toLocaleString("pt-BR", { maximumFractionDigits: decimals })}${suffix}`;
}

function formatSigned(value: number | null, suffix = "", decimals = 1): string {
  if (value === null) return "—";
  const factor = 10 ** decimals;
  const rounded = Math.round(value * factor) / factor;
  const safe = Object.is(rounded, -0) || rounded === 0 ? 0 : rounded;
  const sign = safe > 0 ? "+" : "";
  return `${sign}${formatNumber(safe, suffix, decimals)}`;
}

type MetricRow = {
  key: string;
  label: string;
  values: (number | null)[]; // alinhado à ordem das colunas (avaliações)
  format: (v: number | null) => string;
};

function hasDiff(row: MetricRow): boolean {
  return new Set(row.values).size > 1;
}

export function AthleteAssessmentsPanel({
  athleteId,
  athleteName,
  allowCreate = true,
}: {
  athleteId: string;
  athleteName?: string;
  allowCreate?: boolean;
}) {
  const {
    data: assessments,
    isLoading,
    isError,
    refetch,
  } = useAssessments(athleteId);
  const energyBalanceQuery = useEnergyBalance(athleteId);
  const dietsQuery = useDiets(allowCreate ? athleteId : "");
  const athleteDietQuery = useCurrentAthleteDiet(!allowCreate ? athleteId : "");
  const trainingPlansQuery = useTrainingPlans(athleteId);
  const [chartMetricKey, setChartMetricKey] = useState(CHART_METRICS[0].key);
  const [showMilestones, setShowMilestones] = useState(true);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);

  // US-007, critério 3: listagem em ordem cronológica (defensivo — o
  // contrato assumido já pede a lista ordenada, mas o gráfico depende disso).
  const sorted = [...(assessments ?? [])].sort((a, b) =>
    a.assessmentDate.localeCompare(b.assessmentDate)
  );
  const latest = sorted[sorted.length - 1];

  const chartMetric =
    CHART_METRICS.find((m) => m.key === chartMetricKey) ?? CHART_METRICS[0];
  const chartData = sorted
    .map((a) => ({
      isoDate: a.assessmentDate,
      date: formatShortDate(a.assessmentDate),
      value: chartMetric.get(a),
    }))
    .filter((p): p is { isoDate: string; date: string; value: number } => p.value !== null);

  const visibleDiets = allowCreate
    ? (dietsQuery.data ?? [])
    : athleteDietQuery.data
      ? [athleteDietQuery.data]
      : [];
  const milestones: ProtocolMilestone[] = buildProtocolMilestones(
    chartData,
    visibleDiets,
    trainingPlansQuery.data ?? []
  );
  const milestonesByDate = milestones.reduce<Record<string, ProtocolMilestone[]>>(
    (acc, m) => {
      if (m.chartDateLabel) {
        (acc[m.chartDateLabel] ??= []).push(m);
      }
      return acc;
    },
    {}
  );

  function toggleSelected(id: string) {
    setSelectedIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  }

  const selected = sorted.filter((a) => selectedIds.includes(a.id));
  const partitioning =
    selected.length === 2
      ? computeBodyPartitioning(selected[0], selected[1])
      : null;

  const listColumns: Column<Assessment>[] = [
    {
      key: "compare",
      header: "Comparar",
      render: (a) => (
        <input
          type="checkbox"
          checked={selectedIds.includes(a.id)}
          onChange={() => toggleSelected(a.id)}
          aria-label={`Selecionar avaliação de ${formatDate(a.assessmentDate)}`}
        />
      ),
    },
    {
      key: "date",
      header: "Data",
      render: (a) => formatDate(a.assessmentDate),
    },
    {
      key: "weight",
      header: "Peso",
      render: (a) => formatNumber(a.measurements.weightKg, " kg"),
    },
    {
      key: "bodyFat",
      header: "% Gordura",
      render: (a) => formatNumber(a.measurements.bodyFatPercentage, "%"),
    },
    {
      key: "imc",
      header: "IMC",
      render: (a) => formatNumber(a.metrics.imc),
    },
    {
      key: "weightChange",
      header: "Δ Peso",
      render: (a) => formatSigned(a.metrics.weightChangeKg, " kg"),
    },
  ];

  // US-009, critério 3: a comparação inclui todas as métricas registradas
  // (medidas brutas + derivadas).
  const compareRows: MetricRow[] = [
    {
      key: "weight",
      label: "Peso (kg)",
      values: selected.map((a) => a.measurements.weightKg),
      format: (v) => formatNumber(v),
    },
    {
      key: "height",
      label: "Altura (cm)",
      values: selected.map((a) => a.measurements.heightCm),
      format: (v) => formatNumber(v),
    },
    {
      key: "bodyFat",
      label: "% de gordura",
      values: selected.map((a) => a.measurements.bodyFatPercentage),
      format: (v) => formatNumber(v),
    },
    {
      key: "muscleMass",
      label: "Massa muscular (kg)",
      values: selected.map((a) => a.measurements.muscleMassKg),
      format: (v) => formatNumber(v),
    },
    {
      key: "waist",
      label: "Cintura (cm)",
      values: selected.map((a) => a.measurements.waistCm),
      format: (v) => formatNumber(v),
    },
    {
      key: "hip",
      label: "Quadril (cm)",
      values: selected.map((a) => a.measurements.hipCm),
      format: (v) => formatNumber(v),
    },
    {
      key: "imc",
      label: "IMC",
      values: selected.map((a) => a.metrics.imc),
      format: (v) => formatNumber(v),
    },
    {
      key: "tmb",
      label: "TMB (kcal)",
      values: selected.map((a) => a.metrics.tmbKcal),
      format: (v) => formatNumber(v),
    },
    {
      key: "get",
      label: "GET (kcal)",
      values: selected.map((a) => a.metrics.getKcal),
      format: (v) => formatNumber(v),
    },
    {
      key: "weightChangeKg",
      label: "Δ Peso vs. anterior (kg)",
      values: selected.map((a) => a.metrics.weightChangeKg),
      format: (v) => formatSigned(v),
    },
    {
      key: "weightChangePct",
      label: "Δ Peso vs. anterior (%)",
      values: selected.map((a) => a.metrics.weightChangePercent),
      format: (v) => formatSigned(v, "%"),
    },
  ];

  const orderedDeltaPair =
    selected.length === 2
      ? selected[0].assessmentDate >= selected[1].assessmentDate
        ? ([1, 0] as const)
        : ([0, 1] as const)
      : null;

  const compareColumns: Column<MetricRow>[] = [
    {
      key: "metric",
      header: "Métrica",
      render: (row) => (
        <span className={hasDiff(row) ? "assessments__diff" : undefined}>
          {row.label}
        </span>
      ),
    },
    ...selected.map((a, i) => ({
      key: a.id,
      header: formatDate(a.assessmentDate),
      render: (row: MetricRow) => (
        <span className={hasDiff(row) ? "assessments__diff" : undefined}>
          {row.format(row.values[i])}
        </span>
      ),
    })),
    ...(orderedDeltaPair
      ? [
          {
            key: "delta",
            header: "Δ (Diferença)",
            render: (row: MetricRow) => {
              const older = row.values[orderedDeltaPair[0]];
              const newer = row.values[orderedDeltaPair[1]];
              if (typeof older !== "number" || typeof newer !== "number") {
                return "—";
              }
              const diff = newer - older;
              const suffix = row.key === "weightChangePct" ? "%" : "";
              return (
                <span className={diff !== 0 ? "assessments__diff" : undefined}>
                  {formatSigned(diff, suffix)}
                </span>
              );
            },
          } satisfies Column<MetricRow>,
        ]
      : []),
  ];

  return (
    <div className="assessments">
      <div className="assessments__header">
        <h2 className="assessments__title">Avaliações físicas</h2>
        {allowCreate && (
          <ButtonLink
            to={`/coach/athletes/${athleteId}/assessments/new`}
            className="assessments__new">Nova avaliação</ButtonLink>
        )}
      </div>

      {isError ? (
        <StateMessage
          kind="error"
          description="Não foi possível carregar as avaliações. Tente novamente."
          onRetry={() => {
            void refetch();
          }}
        />
      ) : isLoading ? (
        <CardsSkeleton count={2} label="Carregando avaliações..." />
      ) : (
        <>
          {latest && (
            <MetabolicPanel
              weightKg={latest.measurements.weightKg}
              heightCm={latest.measurements.heightCm}
              imc={latest.metrics.imc}
              tmbKcal={energyBalanceQuery.data?.tmbKcal ?? latest.metrics.tmbKcal}
              bmrEquation={latest.bmrEquation}
              activityFactor={latest.activityFactor}
              neatKcal={energyBalanceQuery.data?.neatKcal}
              tefKcal={energyBalanceQuery.data?.tefKcal}
              trainingKcal={energyBalanceQuery.data?.trainingKcal}
              getKcal={energyBalanceQuery.data?.getKcal ?? latest.metrics.getKcal}
              assessmentDate={latest.assessmentDate}
            />
          )}
          <div className="assessments__chart-card">
            <div className="assessments__chart-head">
              <h3 className="assessments__section-title">Evolução · Causa × Efeito</h3>
              <div className="assessments__chart-controls">
                {milestones.length > 0 && (
                  <label className="assessments__milestone-toggle">
                    <input
                      type="checkbox"
                      checked={showMilestones}
                      onChange={(e) => setShowMilestones(e.target.checked)}
                    />
                    Mostrar marcos de protocolo
                  </label>
                )}
                <select
                  className="assessments__metric-filter"
                  value={chartMetricKey}
                  onChange={(e) => setChartMetricKey(e.target.value)}
                  aria-label="Métrica do gráfico"
                >
                  {CHART_METRICS.map((m) => (
                    <option key={m.key} value={m.key}>
                      {m.label}
                    </option>
                  ))}
                </select>
              </div>
            </div>
            {chartData.length >= 2 ? (
              <>
                <div
                  role="img"
                  aria-label={`Gráfico de evolução de ${chartMetric.label} de ${chartData[0].date} a ${chartData[chartData.length - 1].date}`}
                >
                <ResponsiveContainer width="100%" height={290}>
                  <AreaChart
                    data={chartData}
                    margin={{ top: 26, right: 56, bottom: 0, left: 4 }}
                  >
                    <defs>
                      <linearGradient id="pcAssessmentArea" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="5%" stopColor="var(--color-accent)" stopOpacity={0.18} />
                        <stop offset="95%" stopColor="var(--color-accent)" stopOpacity={0.01} />
                      </linearGradient>
                    </defs>
                    <CartesianGrid
                      stroke="var(--color-border)"
                      strokeDasharray="3 3"
                      vertical={false}
                    />
                    <XAxis
                      dataKey="date"
                      tick={{ fill: "var(--color-ink-muted)", fontSize: 12 }}
                      tickLine={false}
                      axisLine={{ stroke: "var(--color-border)" }}
                    />
                    <YAxis
                      tick={{ fill: "var(--color-ink-muted)", fontSize: 12 }}
                      tickLine={false}
                      axisLine={false}
                      width={52}
                      domain={["auto", "auto"]}
                      tickFormatter={(v) =>
                        Number(v).toLocaleString("pt-BR", { maximumFractionDigits: 2 })
                      }
                    />
                    {showMilestones &&
                      Object.entries(milestonesByDate).map(([dateLabel, items]) => {
                        const primary = items[0];
                        return (
                          <ReferenceLine
                            key={dateLabel}
                            x={dateLabel}
                            stroke={
                              primary.kind === "DIET"
                                ? "var(--color-accent)"
                                : "var(--color-success)"
                            }
                            strokeWidth={1.5}
                            strokeDasharray="4 4"
                            label={{
                              value:
                                items.length > 1
                                  ? `${primary.label} +${items.length - 1}`
                                  : primary.label,
                              position: "top",
                              fill:
                                primary.kind === "DIET"
                                  ? "#923214"
                                  : "#157347",
                              fontSize: 11,
                              fontWeight: 600,
                            }}
                          />
                        );
                      })}
                    <Tooltip
                      content={({ active, payload, label }) => {
                        if (!active || !payload || payload.length === 0) return null;
                        const val = payload[0]?.value;
                        const aligned = milestonesByDate[String(label)] ?? [];
                        return (
                          <div className="assessments__tooltip">
                            <div className="assessments__tooltip-date">{String(label)}</div>
                            <div className="assessments__tooltip-value">
                              {chartMetric.label}: {formatNumber(Number(val))}
                            </div>
                            {showMilestones && aligned.length > 0 && (
                              <div className="assessments__tooltip-milestones">
                                {aligned.map((m) => (
                                  <div key={m.id} className="assessments__tooltip-milestone">
                                    <span
                                      className={`assessments__legend-dot assessments__legend-dot--${
                                        m.kind === "DIET" ? "diet" : "training"
                                      }`}
                                    />
                                    <span>
                                      <strong>{m.label}</strong> · {m.detail}
                                    </span>
                                  </div>
                                ))}
                              </div>
                            )}
                          </div>
                        );
                      }}
                    />
                    <Area
                      type="monotone"
                      dataKey="value"
                      name={chartMetric.label}
                      stroke="var(--color-accent)"
                      strokeWidth={2.25}
                      fill="url(#pcAssessmentArea)"
                      dot={{ fill: "var(--color-surface)", stroke: "var(--color-accent)", strokeWidth: 2, r: 4 }}
                      activeDot={{ r: 6, fill: "var(--color-accent)", stroke: "var(--color-surface)", strokeWidth: 2 }}
                    />
                  </AreaChart>
                </ResponsiveContainer>
                </div>
                {showMilestones && milestones.length > 0 && (
                  <div className="assessments__legend" aria-label="Marcos de protocolo no gráfico">
                    {milestones.map((m) => (
                      <span key={m.id} className="assessments__legend-chip">
                        <span
                          className={`assessments__legend-dot assessments__legend-dot--${
                            m.kind === "DIET" ? "diet" : "training"
                          }`}
                        />
                        <strong>{m.label}</strong>
                        <span className="assessments__legend-meta">
                          {formatShortDate(m.effectiveDate)} · {m.detail}
                          {m.afterLatestAssessment ? " · após últ. aval." : ""}
                        </span>
                      </span>
                    ))}
                  </div>
                )}
              </>
            ) : (
              <p className="assessments__chart-hint">
                Registre ao menos duas avaliações com "
                {chartMetric.label.toLowerCase()}" para ver a evolução.
              </p>
            )}
          </div>

          <h3 className="assessments__section-title">Histórico</h3>
          {!allowCreate && (
            <p className="assessments__chart-hint">
              <strong>Legenda:</strong> IMC = Índice de Massa Corporal · TMB = Taxa Metabólica
              Basal (kcal em repouso) · GET = Gasto Energético Total diário.
            </p>
          )}
          <DataTable
            columns={listColumns}
            rows={sorted}
            rowKey={(a) => a.id}
            emptyMessage="Nenhuma avaliação registrada."
          />

          {selectedIds.length === 1 && (
            <p className="assessments__chart-hint" role="status">
              Selecione mais 1 avaliação para comparar lado a lado.{" "}
              <button
                type="button"
                className="assessments__link-btn"
                onClick={() => setSelectedIds([])}
              >
                Limpar seleção
              </button>
            </p>
          )}

          {selected.length >= 2 && (
            <>
              <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: "var(--space-2)", flexWrap: "wrap" }}>
                <h3 className="assessments__section-title">
                  Comparação ({selected.length} avaliações)
                </h3>
                <div style={{ display: "flex", alignItems: "center", gap: "var(--space-2)", flexWrap: "wrap" }}>
                  {allowCreate && (
                    <CopySummaryButton<AssessmentSummaryLevel>
                      title="Comparativo de Avaliações Físicas"
                      versionTag={`${selected.length} aval.`}
                      levels={[
                        { value: "executive", label: "Executivo" },
                        { value: "full", label: "Completo" },
                      ]}
                      defaultLevel="executive"
                      getText={(level) =>
                        formatAssessmentComparisonSummary({
                          assessments: selected,
                          athleteName,
                          level,
                        })
                      }
                      getCardData={() => ({
                        kind: "assessment",
                        assessments: selected,
                        athleteName,
                      })}
                    />
                  )}
                  <Button
                    type="button"
                    variant="ghost"
                    fullWidth={false}
                    onClick={() => setSelectedIds([])}
                  >
                    Limpar seleção
                  </Button>
                </div>
              </div>
              {partitioning && (
                <section
                  className="assessments__partition"
                  aria-label="Síntese de Particionamento Corporal"
                >
                  <div className="assessments__partition-head">
                    <div>
                      <h4 className="assessments__partition-title">
                        Síntese de Particionamento Corporal
                      </h4>
                      <span className="assessments__partition-sub">
                        {formatShortDate(selected[0].assessmentDate)} →{" "}
                        {formatShortDate(selected[1].assessmentDate)} ·{" "}
                        {partitioning.daysBetween} dia(s) (
                        {partitioning.weeksBetween.toLocaleString("pt-BR", {
                          maximumFractionDigits: 2,
                        })}{" "}
                        sem)
                      </span>
                    </div>
                    {partitioning.catabolismWarning && (
                      <span className="assessments__partition-warn" role="status">
                        <Icon name="alert-triangle" size={14} />
                        Alerta de perda magra / ritmo elevado
                      </span>
                    )}
                  </div>

                  <dl className="assessments__partition-grid">
                    <div className="assessments__partition-kpi">
                      <dt>Velocidade semanal</dt>
                      <dd>
                        {partitioning.weeklyWeightChangeKg != null
                          ? `${formatSigned(partitioning.weeklyWeightChangeKg, " kg/sem", 2)}`
                          : "—"}
                      </dd>
                      <small>
                        {partitioning.weeklyWeightChangePercent != null
                          ? `${formatSigned(partitioning.weeklyWeightChangePercent, "%/sem", 2)}`
                          : "Intervalo de mesmo dia"}
                      </small>
                    </div>

                    <div className="assessments__partition-kpi">
                      <dt>Δ Massa Gorda</dt>
                      <dd
                        className={
                          partitioning.fatMassChangeKg != null &&
                          partitioning.fatMassChangeKg < 0
                            ? "is-good"
                            : ""
                        }
                      >
                        {partitioning.fatMassChangeKg != null
                          ? formatSigned(partitioning.fatMassChangeKg, " kg")
                          : "—"}
                      </dd>
                      <small>
                        {partitioning.fatMassFromKg != null && partitioning.fatMassToKg != null
                          ? `${formatNumber(partitioning.fatMassFromKg)} → ${formatNumber(partitioning.fatMassToKg)} kg`
                          : "Registre %GC nas duas"}
                      </small>
                    </div>

                    <div className="assessments__partition-kpi">
                      <dt>
                        {partitioning.leanSource === "MUSCLE_MASS"
                          ? "Δ Massa Muscular"
                          : "Δ Massa Magra (est.)"}
                      </dt>
                      <dd
                        className={
                          partitioning.leanMassChangeKg != null
                            ? partitioning.leanMassChangeKg >= 0
                              ? "is-good"
                              : partitioning.catabolismWarning
                                ? "is-warn"
                                : ""
                            : ""
                        }
                      >
                        {partitioning.leanMassChangeKg != null
                          ? formatSigned(partitioning.leanMassChangeKg, " kg")
                          : "—"}
                      </dd>
                      <small>
                        {partitioning.leanLossSharePercent != null
                          ? `${partitioning.leanLossSharePercent}% da perda total`
                          : partitioning.leanSource
                            ? "Baseado nas medições"
                            : "Registre %GC ou massa muscular"}
                      </small>
                    </div>

                    <div className="assessments__partition-kpi">
                      <dt>Relação Cintura / Altura</dt>
                      <dd>
                        {partitioning.waistToHeightTo != null
                          ? formatNumber(partitioning.waistToHeightTo, "", 2)
                          : "—"}
                      </dd>
                      <small>
                        {partitioning.waistToHeightChange != null
                          ? `${formatSigned(partitioning.waistToHeightChange, "", 2)} vs anterior`
                          : "Registre cintura nas duas"}
                      </small>
                    </div>
                  </dl>

                  {partitioning.fatMassChangeKg != null &&
                    partitioning.leanMassChangeKg != null &&
                    (Math.abs(partitioning.fatMassChangeKg) +
                      Math.abs(partitioning.leanMassChangeKg) >
                      0) && (
                      <div className="assessments__partition-bar">
                        {(() => {
                          const absFat = Math.abs(partitioning.fatMassChangeKg);
                          const absLean = Math.abs(partitioning.leanMassChangeKg);
                          const total = absFat + absLean;
                          const fatPct = Math.round((absFat / total) * 100);
                          const leanPct = 100 - fatPct;
                          return (
                            <>
                              <div className="assessments__partition-track" aria-hidden="true">
                                <span
                                  className="assessments__partition-seg--fat"
                                  style={{ width: `${fatPct}%` }}
                                />
                                <span
                                  className="assessments__partition-seg--lean"
                                  style={{ width: `${leanPct}%` }}
                                />
                              </div>
                              <div className="assessments__partition-bar-meta">
                                <span>Gordura: {fatPct}% da mudança</span>
                                <span>Magra / muscular: {leanPct}% da mudança</span>
                              </div>
                            </>
                          );
                        })()}
                      </div>
                    )}
                </section>
              )}

              <DataTable
                columns={compareColumns}
                rows={compareRows}
                rowKey={(r) => r.key}
              />
            </>
          )}
        </>
      )}
    </div>
  );
}
