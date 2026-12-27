import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { DataTable, Column } from "@/components/ui/DataTable";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { Modal } from "@/components/ui/Modal";
import { Button } from "@/components/ui/Button";
import { ButtonLink } from "@/components/ui/ButtonLink";
import { CopySummaryButton } from "@/components/ui/CopySummaryButton";
import { MetabolicPanel } from "@/components/ui/MetabolicPanel";
import { formatDietSummary, type DietSummaryLevel } from "@/lib/whatsapp-summary";
import { CardsSkeleton } from "@/components/ui/Skeleton";
import { WhatIfSimulatorModal } from "@/components/ui/WhatIfSimulatorModal";
import type { WhatIfPrefill } from "@/lib/energy-simulation";
import { useAssessments } from "@/lib/assessments";
import {
  DietStatus,
  DietVersion,
  DIET_STATUS_FLOW,
  MacroKey,
  OBJECTIVE_LABEL,
  STATUS_LABEL,
  computeDerivedMacros,
  findCurrentDietVersion,
  formatAuditAuthor,
  useDietEnergyBalance,
  useDiets,
  useChangeDietStatus,
} from "@/lib/diets";
import "./AthleteDiets.css";

// T-034 — Painel "Dietas" da ficha do atleta (épico E3: US-011, US-014,
// US-015, US-016, US-017). Persona: Coach.
//
// Regras de negócio refletidas aqui (ver lib/diets.ts — espelho do domínio):
// - nenhuma edição sobrescreve (US-015): a ação de conteúdo é sempre
//   "Nova versão", nunca editar no lugar;
// - fluxo de status travado (US-017): o card da versão atual só oferece a
//   PRÓXIMA transição (Rascunho -> Em Revisão -> Aprovada -> Arquivada);
//   versões antigas (readOnly) não têm ação alguma;
// - auditoria (US-016): cada linha mostra quando, quem (UUID, o núcleo não
//   expõe nomes) e o motivo de cada versão;
// - comparação de versões lado a lado (US-015, critério 3): mesma técnica do
//   DataTable transposto da T-027, com destaque nas diferenças.

function formatInstant(iso: string): string {
  return new Date(iso).toLocaleString("pt-BR", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function formatShortDate(iso: string): string {
  const normalized = /^\d{4}-\d{2}-\d{2}$/.test(iso) ? `${iso}T00:00:00` : iso;
  return new Date(normalized).toLocaleDateString("pt-BR", {
    day: "2-digit",
    month: "2-digit",
    year: "2-digit",
  });
}

function formatNumber(value: number, suffix = ""): string {
  return `${value.toLocaleString("pt-BR", { maximumFractionDigits: 1 })}${suffix}`;
}

function isHttpStatus(error: unknown, status: number): boolean {
  if (error && typeof error === "object" && "response" in error) {
    const response = (error as { response?: { status?: number } }).response;
    return response?.status === status;
  }
  return false;
}

const MACRO_LABEL: Record<MacroKey, string> = {
  protein: "Proteínas",
  carbohydrates: "Carboidratos",
  fat: "Gorduras",
};

// Ação ofertada pelo card da versão atual = sempre a próxima transição do
// fluxo travado (US-017). Os textos do modal de confirmação explicam a
// consequência — a transição não tem volta.
const TRANSITION_ACTION: Record<DietStatus, string> = {
  DRAFT: "Enviar para revisão",
  IN_REVIEW: "Aprovar dieta",
  APPROVED: "Arquivar dieta",
  ARCHIVED: "",
};

type TransitionCopy = {
  title: string;
  body: (version: number) => string;
};

const TRANSITION_COPY: Record<DietStatus, TransitionCopy> = {
  DRAFT: {
    title: "Enviar para revisão",
    body: (n) =>
      `A v${n} sai de Rascunho e vai para Em Revisão. O fluxo é travado: depois disso só é possível aprovar — qualquer correção gera uma nova versão e congela a v${n}.`,
  },
  IN_REVIEW: {
    title: "Aprovar dieta",
    body: (n) =>
      `A v${n} sai de Em Revisão e vira a versão aprovada (vigente) da dieta do atleta. Mudanças futuras geram novas versões a partir dela.`,
  },
  APPROVED: {
    title: "Arquivar dieta",
    body: (n) =>
      `A v${n} sai de Aprovada e vai para Arquivada — estado terminal do fluxo de aprovação. Um novo ciclo para o atleta começa como nova versão.`,
  },
  ARCHIVED: {
    title: "",
    body: () => "",
  },
};

type CompareRow = {
  key: string;
  label: string;
  values: (string | null)[]; // alinhado à ordem das colunas (versões)
};

function hasDiff(row: CompareRow): boolean {
  return new Set(row.values).size > 1;
}

export function AthleteDietsPanel({
  athleteId,
  athleteName,
}: {
  athleteId: string;
  athleteName?: string;
}) {
  const { data: versions, isLoading, isError } = useDiets(athleteId);
  const { data: assessments } = useAssessments(athleteId);
  const changeStatus = useChangeDietStatus(athleteId);
  const navigate = useNavigate();
  const [whatIfOpen, setWhatIfOpen] = useState(false);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [pendingTransition, setPendingTransition] = useState<DietStatus | null>(
    null
  );
  const [transitionError, setTransitionError] = useState(false);
  // Fecha o modal de confirmação e limpa o erro da tentativa anterior.
  function closeTransitionModal() {
    setPendingTransition(null);
    setTransitionError(false);
  }

  // soft-delete (regra inegociável 5): versões deletadas nunca aparecem.
  const active = (versions ?? [])
    .filter((v) => !v.deleted)
    .sort((a, b) => a.version - b.version);
  const current = findCurrentDietVersion(active);

  const latestWeightKg =
    [...(assessments ?? [])].sort((a, b) =>
      b.assessmentDate.localeCompare(a.assessmentDate)
    )[0]?.measurements.weightKg ?? null;

  const energyBalance = useDietEnergyBalance(current?.id ?? "");
  const derived = current
    ? computeDerivedMacros(current.macros, latestWeightKg)
    : null;
  const energyBalanceMissingAssessment =
    energyBalance.isError && isHttpStatus(energyBalance.error, 409);

  // #315 — handoff: nada é persistido; o editor recebe o cenário via router state.
  function handleUseSimulation(prefill: WhatIfPrefill) {
    setWhatIfOpen(false);
    navigate(
      current
        ? `/coach/athletes/${athleteId}/diets/${current.id}/new-version`
        : `/coach/athletes/${athleteId}/diets/new`,
      { state: { whatIfPrefill: prefill } }
    );
  }

  function toggleSelected(id: string) {
    setSelectedIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  }

  async function confirmTransition() {
    if (!current || !pendingTransition) return;
    setTransitionError(false);
    try {
      await changeStatus.mutateAsync({
        versionId: current.id,
        payload: { status: pendingTransition },
      });
      setPendingTransition(null);
    } catch {
      setTransitionError(true);
    }
  }

  const selected = active.filter((v) => selectedIds.includes(v.id));

  const listColumns: Column<DietVersion>[] = [
    {
      key: "compare",
      header: "Comparar",
      render: (v) => (
        <input
          type="checkbox"
          checked={selectedIds.includes(v.id)}
          onChange={() => toggleSelected(v.id)}
          aria-label={`Selecionar versão v${v.version} para comparação`}
        />
      ),
    },
    {
      key: "version",
      header: "Versão",
      render: (v) => {
        const isCurrent = current?.id === v.id;
        return (
          <span
            className={
              "diets__ver" +
              (isCurrent ? " diets__ver--current" : "") +
              (v.readOnly ? " diets__ver--frozen" : "")
            }
            title={
              v.readOnly
                ? `v${v.version} imutável — congelada quando uma versão posterior foi criada`
                : isCurrent
                  ? "Versão atual da dieta"
                  : undefined
            }
          >
            v{v.version}
          </span>
        );
      },
    },
    {
      key: "status",
      header: "Status",
      render: (v) => <StatusBadge status={v.status} />,
    },
    {
      key: "objective",
      header: "Objetivo",
      render: (v) => OBJECTIVE_LABEL[v.objective],
    },
    {
      key: "calories",
      header: "Calorias",
      render: (v) => (
        <span className="diets__mono">
          {formatNumber(v.macros.calories, " kcal")}
        </span>
      ),
    },
    {
      key: "audit",
      header: "Auditoria",
      render: (v) => (
        <span className="diets__audit">
          <span
            className="diets__audit-meta"
            title={`ID completo: ${v.createdBy}`}
          >
            {formatInstant(v.createdAt)} · por {formatAuditAuthor(v.createdBy, v.createdByName)}
          </span>
          <span className="diets__audit-reason">
            {v.changeReason ? `Motivo: ${v.changeReason}` : "—"}
          </span>
        </span>
      ),
    },
    {
      key: "actions",
      header: "Ações",
      render: (v) => (
        <span className="diets__row-actions">
          <Link
            className="diets__link"
            to={`/coach/athletes/${athleteId}/diets/${v.id}`}
          >
            Ver detalhes
          </Link>
          {v.status === "DRAFT" && !v.readOnly && (
            <Link
              className="diets__link"
              to={`/coach/athletes/${athleteId}/diets/${v.id}/meals`}
            >
              Gerenciar refeições
            </Link>
          )}
        </span>
      ),
    },
  ];

  // US-015, critério 3: comparação lado a lado do conteúdo (objetivo +
  // macros) e da trilha de auditoria entre as versões selecionadas.
  const compareRows: CompareRow[] = [
    {
      key: "objective",
      label: "Objetivo",
      values: selected.map((v) => OBJECTIVE_LABEL[v.objective]),
    },
    {
      key: "calories",
      label: "Calorias (kcal)",
      values: selected.map((v) => formatNumber(v.macros.calories)),
    },
    {
      key: "protein",
      label: "Proteínas (g)",
      values: selected.map((v) => formatNumber(v.macros.protein)),
    },
    {
      key: "carbohydrates",
      label: "Carboidratos (g)",
      values: selected.map((v) => formatNumber(v.macros.carbohydrates)),
    },
    {
      key: "fat",
      label: "Gorduras (g)",
      values: selected.map((v) => formatNumber(v.macros.fat)),
    },
    {
      key: "status",
      label: "Status",
      values: selected.map((v) => STATUS_LABEL[v.status]),
    },
    {
      key: "changeReason",
      label: "Motivo da alteração",
      values: selected.map((v) => v.changeReason),
    },
  ];

  const compareColumns: Column<CompareRow>[] = [
    {
      key: "field",
      header: "Campo",
      render: (row) => (
        <span className={hasDiff(row) ? "diets__diff" : undefined}>
          {row.label}
        </span>
      ),
    },
    ...selected.map((v, i) => ({
      key: v.id,
      header: `v${v.version} · ${formatShortDate(v.createdAt)}`,
      render: (row: CompareRow) => (
        <span className={hasDiff(row) ? "diets__diff" : undefined}>
          {row.values[i] ?? "—"}
        </span>
      ),
    })),
  ];

  const nextTransition = current ? DIET_STATUS_FLOW[current.status] : null;

  return (
    <div className="diets">
      <div className="diets__header">
        <h2 className="diets__title">Dieta</h2>
      </div>

      {isError && (
        <p className="diets__error" role="alert">
          Não foi possível carregar a dieta. Tente novamente.
        </p>
      )}

      {isLoading ? (
        <CardsSkeleton count={2} label="Carregando dieta..." />
      ) : active.length === 0 ? (
        <div className="diets__empty">
          <p>Nenhuma dieta registrada para este atleta.</p>
          <p className="diets__empty-hint">
            Dietas são versionadas: nenhuma alteração sobrescreve — toda edição
            cria uma nova versão (v1 → v2 → v3…), com motivo registrado.
          </p>
          <ButtonLink to={`/coach/athletes/${athleteId}/diets/new`}>Criar dieta</ButtonLink>
        </div>
      ) : (
        <>
          {current && (
            <section className="diets__current" aria-label="Versão atual">
              <div className="diets__current-row">
                <span className="diets__ver diets__ver--current">
                  v{current.version}
                </span>
                <StatusBadge status={current.status} />
                <span className="diets__meta" title={`ID completo: ${current.createdBy}`}>
                  versão atual · criada em {formatInstant(current.createdAt)}{" "}
                  por {formatAuditAuthor(current.createdBy, current.createdByName)}
                </span>
              </div>
              {derived && (
                <div className="diets__macros-grid" aria-label="Macronutrientes da versão atual">
                  <div className="diets__macro-card">
                    <span className="diets__macro-label">Calorias</span>
                    <span className="diets__macro-value">
                      {formatNumber(current.macros.calories, " kcal")}
                    </span>
                    {derived.kcalPerKg != null && (
                      <span className="diets__macro-sub">
                        {formatNumber(derived.kcalPerKg, " kcal/kg")}
                      </span>
                    )}
                  </div>
                  <div className="diets__macro-card">
                    <span className="diets__macro-label">Proteínas</span>
                    <span className="diets__macro-value">
                      {formatNumber(current.macros.protein, " g")}
                    </span>
                    <span className="diets__macro-sub">
                      {formatNumber(derived.proteinPct, "% kcal")}
                      {derived.proteinPerKg != null &&
                        ` · ${formatNumber(derived.proteinPerKg, " g/kg")}`}
                    </span>
                  </div>
                  <div className="diets__macro-card">
                    <span className="diets__macro-label">Carboidratos</span>
                    <span className="diets__macro-value">
                      {formatNumber(current.macros.carbohydrates, " g")}
                    </span>
                    <span className="diets__macro-sub">
                      {formatNumber(derived.carbsPct, "% kcal")}
                      {derived.carbsPerKg != null &&
                        ` · ${formatNumber(derived.carbsPerKg, " g/kg")}`}
                    </span>
                  </div>
                  <div className="diets__macro-card">
                    <span className="diets__macro-label">Gorduras</span>
                    <span className="diets__macro-value">
                      {formatNumber(current.macros.fat, " g")}
                    </span>
                    <span className="diets__macro-sub">
                      {formatNumber(derived.fatPct, "% kcal")}
                      {derived.fatPerKg != null &&
                        ` · ${formatNumber(derived.fatPerKg, " g/kg")}`}
                    </span>
                  </div>
                </div>
              )}
              {derived && (derived.hasCalorieInconsistency || derived.zeroMacros.length > 0) && (
                <div className="diets__warnings" role="status" aria-label="Avisos nutricionais">
                  {derived.hasCalorieInconsistency && (
                    <div className="diets__warning">
                      Aviso nutricional: a soma dos macronutrientes pela regra 4/4/9 (
                      {formatNumber(derived.kcalFromMacros, " kcal")}) diverge das calorias
                      informadas ({formatNumber(current.macros.calories, " kcal")}) em{" "}
                      {formatNumber(Math.abs(derived.calorieDeltaPct), "%")}.
                    </div>
                  )}
                  {derived.zeroMacros.length > 0 && (
                    <div className="diets__warning">
                      Aviso nutricional: macronutriente(s) zerado(s):{" "}
                      {derived.zeroMacros.map((k) => MACRO_LABEL[k]).join(", ")}.
                    </div>
                  )}
                </div>
              )}
              {(energyBalance.data || energyBalanceMissingAssessment) && (
                <MetabolicPanel
                  weightKg={energyBalance.data?.weightKg}
                  tmbKcal={energyBalance.data?.tmbKcal}
                  neatKcal={energyBalance.data?.neatKcal}
                  tefKcal={energyBalance.data?.tefKcal}
                  trainingKcal={energyBalance.data?.trainingKcal}
                  getKcal={energyBalance.data?.getKcal}
                  assessmentDate={energyBalance.data?.basedOnAssessmentDate}
                  classification={energyBalance.data?.classification}
                  balanceKcal={energyBalance.data?.balanceKcal}
                  missingAssessmentHref={`/coach/athletes/${athleteId}/assessments/new`}
                  onSimulate={energyBalance.data ? () => setWhatIfOpen(true) : undefined}
                />
              )}
              {nextTransition && (
                <p className="diets__meta">
                  Próxima transição permitida: {STATUS_LABEL[current.status]} →{" "}
                  {STATUS_LABEL[nextTransition]} (o fluxo de status é travado).
                </p>
              )}
              <div className="diets__current-actions">
                <CopySummaryButton<DietSummaryLevel>
                  title={`Nota de Entrega — Dieta v${current.version}`}
                  versionTag={`v${current.version}`}
                  levels={[
                    { value: "executive", label: "Executivo" },
                    { value: "full", label: "Completo" },
                    ...(current.meals.length > 0
                      ? [{ value: "shopping-list" as const, label: "Lista de compras" }]
                      : []),
                  ]}
                  defaultLevel="executive"
                  getText={(level) =>
                    formatDietSummary({
                      diet: current,
                      athleteName,
                      energyBalance: energyBalance.data ?? null,
                      level,
                    })
                  }
                  getCardData={() => ({
                    kind: "diet",
                    diet: current,
                    athleteName,
                    energyBalance: energyBalance.data ?? null,
                  })}
                />
                <ButtonLink
                  to={`/coach/athletes/${athleteId}/diets/${current.id}`}
                  variant="ghost"
                >
                  Ver detalhes
                </ButtonLink>
                {current.status === "DRAFT" && !current.readOnly && (
                  <ButtonLink
                    to={`/coach/athletes/${athleteId}/diets/${current.id}/meals`}
                    variant="ghost"
                  >
                    Gerenciar refeições
                  </ButtonLink>
                )}
                <ButtonLink
                  to={`/coach/athletes/${athleteId}/diets/${current.id}/new-version`} variant="ghost">Nova versão (não sobrescreve)</ButtonLink>
                {nextTransition ? (
                  <Button onClick={() => setPendingTransition(nextTransition)}>
                    {TRANSITION_ACTION[current.status]}
                  </Button>
                ) : (
                  <p className="diets__flow-end">
                    Estado terminal (Arquivada) — sem transições restantes.
                    Alterações geram nova versão.
                  </p>
                )}
              </div>
            </section>
          )}

          <h3 className="diets__section-title">
            Histórico de versões
            {current && (
              <span className="diets__meta">
                {" "}
                — versões anteriores são somente leitura
              </span>
            )}
          </h3>
          <DataTable
            columns={listColumns}
            rows={active}
            rowKey={(v) => v.id}
            emptyMessage="Nenhuma versão registrada."
          />

          {selectedIds.length === 1 && (
            <p className="diets__meta" role="status">
              Selecione mais 1 versão para comparar lado a lado.{" "}
              <button
                type="button"
                className="diets__link-btn"
                onClick={() => setSelectedIds([])}
              >
                Limpar seleção
              </button>
            </p>
          )}

          {selected.length >= 2 && (
            <>
              <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: "var(--space-2)" }}>
                <h3 className="diets__section-title">
                  Comparação ({selected.length} versões)
                </h3>
                <Button
                  type="button"
                  variant="ghost"
                  onClick={() => setSelectedIds([])}
                >
                  Limpar seleção
                </Button>
              </div>
              <DataTable
                columns={compareColumns}
                rows={compareRows}
                rowKey={(r) => r.key}
              />
            </>
          )}
        </>
      )}

      {energyBalance.data && (
        <WhatIfSimulatorModal
          open={whatIfOpen}
          onClose={() => setWhatIfOpen(false)}
          baseline={energyBalance.data}
          currentDiet={current ? current.macros : null}
          currentBalanceKcal={energyBalance.data.balanceKcal}
          weightKg={energyBalance.data.weightKg}
          useLabel={current ? "Usar na nova versão de Dieta" : "Usar na nova dieta (v1)"}
          onUse={handleUseSimulation}
        />
      )}

      <Modal
        open={pendingTransition !== null}
        title={pendingTransition && current ? TRANSITION_COPY[current.status].title : ""}
        onClose={closeTransitionModal}
      >
        {pendingTransition && current && (
          <>
            <p>
              <StatusBadge status={current.status} /> →{" "}
              <StatusBadge status={pendingTransition} />
            </p>
            <p>{TRANSITION_COPY[current.status].body(current.version)}</p>
            {transitionError && (
              <p className="diets__error" role="alert">
                Não foi possível concluir a transição. Verifique o estado atual da
                versão.
              </p>
            )}
            <div className="pc-modal__actions">
              <Button
                type="button"
                variant="ghost"
                onClick={closeTransitionModal}
              >
                Cancelar
              </Button>
              <Button
                type="button"
                loading={changeStatus.isPending}
                onClick={confirmTransition}
              >
                Confirmar
              </Button>
            </div>
          </>
        )}
      </Modal>
    </div>
  );
}
