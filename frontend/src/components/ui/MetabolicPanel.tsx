import { useState } from "react";
import { BMR_EQUATION_LABEL, type BmrEquation } from "@/lib/assessments";
import type { EnergyClassification } from "@/lib/diets";
import { ButtonLink } from "./ButtonLink";
import { Icon } from "./Icon";
import { Skeleton } from "./Skeleton";
import { StateMessage } from "./StateMessage";
import "./MetabolicPanel.css";

type MetabolicPanelProps = {
  title?: string;
  weightKg?: number | null;
  heightCm?: number | null;
  imc?: number | null;
  tmbKcal?: number | null;
  bmrEquation?: BmrEquation | null;
  activityFactor?: number | null;
  neatKcal?: number | null;
  tefKcal?: number | null;
  trainingKcal?: number | null;
  getKcal?: number | null;
  assessmentDate?: string | null;
  classification?: EnergyClassification | null;
  balanceKcal?: number | null;
  isLoading?: boolean;
  isError?: boolean;
  onRetry?: () => void;
  missingAssessmentHref?: string;
  defaultExpanded?: boolean;
  /** Quando informado, exibe o CTA "Simular ajuste (What-If)" (#315). */
  onSimulate?: () => void;
};

const CLASSIFICATION_LABEL: Record<EnergyClassification, string> = {
  DEFICIT: "Déficit",
  MAINTENANCE: "Manutenção",
  SURPLUS: "Superávit",
};

function formatKcal(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return "—";
  return `${Math.round(value).toLocaleString("pt-BR")} kcal`;
}

function formatNum(value: number | null | undefined, suffix = ""): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return "—";
  return `${value.toLocaleString("pt-BR", { maximumFractionDigits: 1 })}${suffix}`;
}

function formatShortDate(iso: string): string {
  const [y, m, d] = iso.split("-");
  if (!y || !m || !d) return iso;
  return `${d}/${m}/${y}`;
}

export function MetabolicPanel({
  title = "Cálculos metabólicos",
  weightKg,
  heightCm,
  imc,
  tmbKcal,
  bmrEquation,
  activityFactor,
  neatKcal,
  tefKcal,
  trainingKcal,
  getKcal,
  assessmentDate,
  classification,
  balanceKcal,
  isLoading = false,
  isError = false,
  onRetry,
  missingAssessmentHref,
  defaultExpanded = false,
  onSimulate,
}: MetabolicPanelProps) {
  const [expanded, setExpanded] = useState(defaultExpanded);

  if (isLoading) {
    return (
      <section className="pc-metabolic" aria-label={title} role="status" aria-busy="true">
        <span className="sr-only">Carregando cálculos metabólicos…</span>
        <div className="pc-metabolic__head">
          <Skeleton width={180} height={18} />
          <Skeleton width={140} height={36} />
        </div>
        <div className="pc-metabolic__kpis">
          {Array.from({ length: 5 }).map((_, idx) => (
            <div key={idx} className="pc-metabolic__kpi">
              <Skeleton width="55%" height={10} />
              <Skeleton width="75%" height={18} />
            </div>
          ))}
        </div>
      </section>
    );
  }

  if (isError) {
    return (
      <section className="pc-metabolic" aria-label={title}>
        <StateMessage
          kind="error"
          description="Não foi possível carregar os cálculos metabólicos."
          onRetry={onRetry}
        />
      </section>
    );
  }

  if (getKcal === null || getKcal === undefined) {
    return (
      <section className="pc-metabolic" aria-label={title}>
        <StateMessage
          kind="warning"
          title="Cálculos metabólicos indisponíveis"
          description="Registre uma avaliação física com peso e altura para calcular TMB e GCDT integrado."
          actions={
            missingAssessmentHref ? (
              <ButtonLink to={missingAssessmentHref} variant="ghost">
                Registrar avaliação
              </ButtonLink>
            ) : undefined
          }
        />
      </section>
    );
  }

  const resolvedNeat =
    neatKcal ??
    (tmbKcal && activityFactor ? Math.max(0, Math.round(tmbKcal * (activityFactor - 1))) : 0);
  const resolvedTef = tefKcal ?? 0;
  const resolvedTraining = trainingKcal ?? 0;

  return (
    <section className="pc-metabolic" aria-label={title}>
      <div className="pc-metabolic__head">
        <div className="pc-metabolic__title-group">
          <h2 className="pc-metabolic__title">{title}</h2>
          {bmrEquation && (
            <span className="pc-metabolic__tag">
              {BMR_EQUATION_LABEL[bmrEquation]}
              {activityFactor ? ` · ${activityFactor.toLocaleString("pt-BR")}` : ""}
            </span>
          )}
          {classification && (
            <span className="pc-metabolic__badge">
              {CLASSIFICATION_LABEL[classification]}
            </span>
          )}
        </div>
        <div className="pc-metabolic__head-actions">
          {onSimulate && (
            <button
              type="button"
              className="pc-metabolic__simulate"
              onClick={onSimulate}
            >
              <Icon name="activity" size={14} />
              <span>Simular ajuste (What-If)</span>
            </button>
          )}
          <button
            type="button"
            className="pc-metabolic__toggle"
            aria-expanded={expanded}
            onClick={() => setExpanded((prev) => !prev)}
          >
            <span>{expanded ? "Ocultar decomposição" : "Ver decomposição do GCDT"}</span>
            <Icon
              name="chevron-right"
              size={14}
              className={`pc-metabolic__chevron${expanded ? " pc-metabolic__chevron--open" : ""}`}
            />
          </button>
        </div>
      </div>

      <dl className="pc-metabolic__kpis">
        {weightKg !== undefined && weightKg !== null && (
          <div className="pc-metabolic__kpi">
            <dt>Peso</dt>
            <dd>{formatNum(weightKg, " kg")}</dd>
          </div>
        )}
        {heightCm !== undefined && heightCm !== null && (
          <div className="pc-metabolic__kpi">
            <dt>Altura</dt>
            <dd>{formatNum(heightCm, " cm")}</dd>
          </div>
        )}
        {imc !== undefined && imc !== null && (
          <div className="pc-metabolic__kpi">
            <dt>IMC</dt>
            <dd>{formatNum(imc)}</dd>
          </div>
        )}
        <div className="pc-metabolic__kpi">
          <dt>TMB</dt>
          <dd>{formatKcal(tmbKcal)}</dd>
        </div>
        <div className="pc-metabolic__kpi">
          <dt>Treino (METs)</dt>
          <dd>{resolvedTraining > 0 ? `+${formatKcal(resolvedTraining)}/dia` : "0 kcal/dia"}</dd>
        </div>
        <div className="pc-metabolic__kpi pc-metabolic__kpi--highlight">
          <dt>GET integrado</dt>
          <dd>{formatKcal(getKcal)}/dia</dd>
        </div>
        {balanceKcal !== undefined && balanceKcal !== null && (
          <div className="pc-metabolic__kpi">
            <dt>Balanço vs GET</dt>
            <dd>
              {balanceKcal > 0 ? "+" : ""}
              {formatKcal(balanceKcal)}
            </dd>
          </div>
        )}
      </dl>

      {expanded && (
        <div className="pc-metabolic__breakdown">
          <div className="pc-metabolic__formula">
            <span>
              TMB <strong>{formatKcal(tmbKcal)}</strong>
            </span>
            <span aria-hidden="true">+</span>
            <span>
              NEAT <strong>{formatKcal(resolvedNeat)}</strong>
            </span>
            <span aria-hidden="true">+</span>
            <span>
              TEF <strong>{formatKcal(resolvedTef)}</strong>
            </span>
            <span aria-hidden="true">+</span>
            <span>
              Treino (METs) <strong>{formatKcal(resolvedTraining)}</strong>
            </span>
            <span aria-hidden="true">=</span>
            <span>
              GET <strong>{formatKcal(getKcal)}/dia</strong>
            </span>
          </div>
          <p className="pc-metabolic__origin">
            {assessmentDate
              ? `Baseado na avaliação de ${formatShortDate(assessmentDate)}`
              : "Baseado na avaliação física vigente"}
            {resolvedTraining > 0
              ? ` · inclui gasto médio diário de treino (${Math.round(resolvedTraining * 7).toLocaleString("pt-BR")} kcal/sem)`
              : " · sem plano de treino ativo (considerando apenas TMB + NEAT)"}
            .
          </p>
        </div>
      )}
    </section>
  );
}
