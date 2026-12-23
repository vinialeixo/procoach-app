import { useLayoutEffect, useRef, useState } from "react";
import { useParams, Link, useLocation, useSearchParams } from "react-router-dom";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { AppShell } from "@/layouts/AppShell";
import { COACH_NAV } from "@/lib/coach-nav";
import { AthleteAccessBadge, StatusBadge } from "@/components/ui/StatusBadge";
import { Modal } from "@/components/ui/Modal";
import { SelectField } from "@/components/ui/SelectField";
import { TextareaField } from "@/components/ui/TextareaField";
import { Button } from "@/components/ui/Button";
import { CopyableIdBadge } from "@/components/ui/CopyableIdBadge";
import { ButtonLink } from "@/components/ui/ButtonLink";
import { StateMessage } from "@/components/ui/StateMessage";
import { DetailSkeleton, CardsSkeleton } from "@/components/ui/Skeleton";
import { GOAL_LABEL, SEX_LABEL, useAthlete, useChangeAthleteStatus } from "@/lib/athletes";
import { currentPlanVersion, usePeriodizations, useTrainingPlans } from "@/lib/training";
import { AthleteAssessmentsPanel } from "./AthleteAssessmentsPanel";
import { AthleteDietsPanel } from "./AthleteDietsPanel";
import { AthleteInvitesSection } from "./AthleteInvitesSection";
import { InviteAthleteModal } from "./InviteAthleteModal";
import "./AthleteDetail.css";

// T-022 — Detalhe do atleta + troca de status (US-003, US-005, US-006).
// Persona: Coach. A ficha é o hub das próximas telas (abas: Avaliações,
// Dietas, Treinos, Check-ins). O ID imutável (US-002) fica em destaque.
// Não há exclusão física: status é soft-delete e toda mudança exige motivo
// (vai pro AuditLog, US-005/RF-42). A aba ativa vive na URL (?tab=) para
// deep-linkar direto na seção (ex.: após criar dieta).

const statusSchema = z.object({
  status: z.enum(["ACTIVE", "PAUSED", "FINISHED"], {
    error: "Selecione o novo status",
  }),
  reason: z.string().min(3, "Informe o motivo da alteração"),
});
type StatusForm = z.infer<typeof statusSchema>;

function formatBirthDateWithAge(isoDate: string): string {
  const parts = isoDate.split("-");
  if (parts.length !== 3) return isoDate;
  const [y, m, d] = parts.map(Number);
  if (!y || !m || !d) return isoDate;
  const formatted = `${String(d).padStart(2, "0")}/${String(m).padStart(2, "0")}/${y}`;
  const today = new Date();
  let age = today.getFullYear() - y;
  const monthDiff = today.getMonth() + 1 - m;
  if (monthDiff < 0 || (monthDiff === 0 && today.getDate() < d)) {
    age -= 1;
  }
  return age >= 0 && age < 130 ? `${formatted} (${age} anos)` : formatted;
}

const TABS: { id: string; label: string }[] = [
  { id: "avaliacoes", label: "Avaliações" }, // T-027 — conteúdo real
  { id: "dietas", label: "Dietas" }, // T-034 — conteúdo real
  { id: "treinos", label: "Treinos" },
  { id: "checkins", label: "Check-ins" },
];

export function AthleteDetailPage() {
  const { id = "" } = useParams();
  const location = useLocation();
  const [searchParams, setSearchParams] = useSearchParams();
  // Banners de sucesso ao chegar do cadastro do atleta (US-001, critério 2),
  // do registro de avaliação (T-027) ou do editor de dieta (T-034).
  type DetailNavState = {
    created?: boolean;
    assessmentCreated?: boolean;
    dietVersionCreated?: number;
  };
  const navState = (location.state as DetailNavState | null) ?? {};
  const justCreated = navState.created ?? false;
  const assessmentCreated = navState.assessmentCreated ?? false;
  const dietVersionCreated = navState.dietVersionCreated ?? null;
  const athleteQuery = useAthlete(id);
  const { data: athlete, isLoading, isError } = athleteQuery;
  const periodizationsQuery = usePeriodizations(id);
  const trainingPlansQuery = useTrainingPlans(id);
  const periodizations = periodizationsQuery.data;
  const trainingPlans = trainingPlansQuery.data;
  const activePlan = currentPlanVersion(trainingPlans ?? []);
  const activePeriodization = activePlan
    ? (periodizations ?? []).find((p) => p.id === activePlan.periodizationId)
    : (periodizations ?? [])[0];
  const changeStatus = useChangeAthleteStatus(id);

  const [statusModalOpen, setStatusModalOpen] = useState(false);
  const [inviteModalOpen, setInviteModalOpen] = useState(false);
  const tabsRef = useRef<HTMLDivElement | null>(null);
  const [tabIndicator, setTabIndicator] = useState<{ left: number; width: number } | null>(null);

  // Aba ativa derivada da URL (?tab=): quem volta do editor de dieta cai
  // direto na aba Dietas, sem estado efêmero entre rotas.
  const requestedTab = searchParams.get("tab");
  const activeTab = TABS.some((t) => t.id === requestedTab)
    ? (requestedTab as string)
    : TABS[0].id;

  useLayoutEffect(() => {
    const container = tabsRef.current;
    if (!container) return;
    const update = () => {
      const activeButton = container.querySelector<HTMLButtonElement>(
        `[aria-selected="true"]`
      );
      if (!activeButton) return;
      setTabIndicator({
        left: activeButton.offsetLeft,
        width: activeButton.offsetWidth,
      });
    };
    update();
    if (typeof ResizeObserver === "undefined") return;
    const observer = new ResizeObserver(update);
    observer.observe(container);
    return () => observer.disconnect();
  }, [activeTab, athlete]);

  function selectTab(tabId: string) {
    setSearchParams({ tab: tabId });
  }

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<StatusForm>({ resolver: zodResolver(statusSchema) });

  // Ao fechar sem salvar, descarta o que foi digitado e o erro anterior.
  function closeStatusModal() {
    setStatusModalOpen(false);
    reset();
  }

  async function onChangeStatus(values: StatusForm) {
    try {
      await changeStatus.mutateAsync(values);
      setStatusModalOpen(false);
      reset();
    } catch (error) {
      // Reflete a mensagem real da API quando disponível, ou explica as transições válidas.
      const apiMessage =
        typeof error === "object" &&
        error !== null &&
        "response" in error &&
        typeof (error as { response?: { data?: { message?: unknown } } }).response?.data
          ?.message === "string"
          ? ((error as { response?: { data?: { message?: string } } }).response?.data
              ?.message as string)
          : null;
      setError("root", {
        message:
          apiMessage ??
          "Alteração recusada. Verifique a transição (ex.: atletas finalizados não podem voltar para ativo).",
      });
    }
  }

  if (isError) {
    return (
      <AppShell navItems={COACH_NAV}>
        <StateMessage
          kind="error"
          description="Não foi possível carregar o atleta."
          onRetry={() => {
            void athleteQuery.refetch();
          }}
        />
      </AppShell>
    );
  }

  if (isLoading || !athlete) {
    return (
      <AppShell navItems={COACH_NAV}>
        <DetailSkeleton label="Carregando ficha…" />
      </AppShell>
    );
  }

  return (
    <AppShell navItems={COACH_NAV}>
      <div className="athlete-detail">
        <Link to="/coach/athletes" className="athlete-detail__back">
          &larr; Voltar para a listagem
        </Link>

        {justCreated && (
          <p className="athlete-detail__created" role="status">
            Atleta cadastrado com sucesso.
          </p>
        )}
        {assessmentCreated && (
          <p className="athlete-detail__created" role="status">
            Avaliação registrada com sucesso.
          </p>
        )}
        {dietVersionCreated && (
          <p className="athlete-detail__created" role="status">
            {dietVersionCreated === 1
              ? "Dieta v1 criada com sucesso."
              : `Nova versão v${dietVersionCreated} criada — as anteriores ficaram somente leitura.`}
          </p>
        )}

        <div className="athlete-detail__head">
          <div>
            <h1 className="athlete-detail__name">{athlete.name}</h1>
            <CopyableIdBadge
              value={athlete.id}
              prefix="ID"
              className="athlete-detail__id"
            />
          </div>
          <div className="athlete-detail__status">
            <StatusBadge status={athlete.status} />
            <AthleteAccessBadge athlete={athlete} />
            <Button
              variant="ghost"
              onClick={() => setInviteModalOpen(true)}
              disabled={athlete.hasCredential}
              title={athlete.hasCredential ? "Atleta já possui credencial de acesso" : undefined}
            >
              Convidar para o app
            </Button>
            <Button variant="ghost" onClick={() => setStatusModalOpen(true)}>
              Alterar status
            </Button>
          </div>
        </div>

        <dl className="athlete-detail__grid">
          <div><dt>Sexo</dt><dd>{SEX_LABEL[athlete.sex]}</dd></div>
          <div><dt>Nascimento</dt><dd>{formatBirthDateWithAge(athlete.birthDate)}</dd></div>
          <div><dt>Altura</dt><dd>{athlete.heightCm} cm</dd></div>
          <div><dt>Peso</dt><dd>{athlete.weightKg} kg</dd></div>
          <div className="athlete-detail__goal"><dt>Objetivo</dt><dd>{GOAL_LABEL[athlete.goal]}</dd></div>
        </dl>

        <AthleteInvitesSection
          athlete={athlete}
          onOpenInviteModal={() => setInviteModalOpen(true)}
        />

        <div
          ref={tabsRef}
          className="athlete-detail__tabs"
          role="tablist"
          aria-label="Seções do atleta"
        >
          {tabIndicator && (
            <span
              className="athlete-detail__tab-indicator"
              aria-hidden="true"
              style={{
                width: `${tabIndicator.width}px`,
                transform: `translateX(${tabIndicator.left}px)`,
              }}
            />
          )}
          {TABS.map((tab) => (
            <button
              key={tab.id}
              type="button"
              role="tab"
              id={`tab-${tab.id}`}
              aria-selected={activeTab === tab.id}
              aria-controls="athlete-detail-panel"
              tabIndex={activeTab === tab.id ? 0 : -1}
              className={
                "athlete-detail__tab" +
                (activeTab === tab.id ? " athlete-detail__tab--active" : "")
              }
              onClick={() => selectTab(tab.id)}
              onKeyDown={(event) => {
                const step =
                  event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
                if (!step) return;
                event.preventDefault();
                const index = TABS.findIndex((t) => t.id === activeTab);
                const next = TABS[(index + step + TABS.length) % TABS.length];
                selectTab(next.id);
                document.getElementById(`tab-${next.id}`)?.focus();
              }}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <section
          key={activeTab}
          className="athlete-detail__panel"
          role="tabpanel"
          id="athlete-detail-panel"
          aria-labelledby={`tab-${activeTab}`}
        >
          {activeTab === "avaliacoes" ? (
            <AthleteAssessmentsPanel athleteId={athlete.id} />
          ) : activeTab === "dietas" ? (
            <AthleteDietsPanel athleteId={athlete.id} />
          ) : activeTab === "treinos" ? (
            <div className="athlete-detail__training-summary">
              {periodizationsQuery.isLoading || trainingPlansQuery.isLoading ? (
                <CardsSkeleton count={2} label="Carregando planos de treino…" />
              ) : periodizationsQuery.isError || trainingPlansQuery.isError ? (
                <StateMessage
                  kind="error"
                  description="Não foi possível carregar os planos de treino."
                  onRetry={() => {
                    void periodizationsQuery.refetch();
                    void trainingPlansQuery.refetch();
                  }}
                />
              ) : activePlan ? (
                <>
                  <div style={{ display: "flex", alignItems: "center", gap: "8px", flexWrap: "wrap" }}>
                    <span className="diets__ver diets__ver--current">v{activePlan.version}</span>
                    <strong>{activePlan.name}</strong>
                    <StatusBadge status={activePlan.status} />
                  </div>
                  {activePeriodization && (
                    <p style={{ marginTop: "8px" }}>
                      Periodização: <strong>{activePeriodization.name}</strong>
                    </p>
                  )}
                  {activePlan.description && (
                    <p style={{ marginTop: "6px" }}>{activePlan.description}</p>
                  )}
                  <div style={{ marginTop: "16px" }}>
                    <ButtonLink
                      to={`/coach/training?athlete=${athlete.id}&periodization=${activePlan.periodizationId}&plan=${activePlan.id}`}
                      variant="ghost"
                    >
                      Abrir no editor de treinos
                    </ButtonLink>
                  </div>
                </>
              ) : (
                <p className="athlete-detail__placeholder">
                  Nenhum plano de treino cadastrado para este atleta.{" "}
                  <Link to={`/coach/training?athlete=${athlete.id}`}>
                    Abrir Treinos e biblioteca
                  </Link>
                  .
                </p>
              )}
            </div>
          ) : (
            <p className="athlete-detail__placeholder">
              Os check-ins do atleta estarão disponíveis em breve.
            </p>
          )}
        </section>
      </div>

      <InviteAthleteModal
        open={inviteModalOpen}
        athleteId={athlete.id}
        athleteName={athlete.name}
        defaultEmail={athlete.email}
        onClose={() => setInviteModalOpen(false)}
      />

      <Modal
        open={statusModalOpen}
        title="Alterar status do atleta"
        onClose={closeStatusModal}
      >
        <form onSubmit={handleSubmit(onChangeStatus)} noValidate>
          <SelectField
            label="Novo status"
            placeholder="Selecione"
            hint="Pausado preserva o histórico para retorno futuro. Finalizado encerra o acompanhamento (somente leitura; sem exclusão física)."
            error={errors.status?.message}
            options={[
              { value: "ACTIVE", label: "Ativo" },
              { value: "PAUSED", label: "Pausado" },
              { value: "FINISHED", label: "Finalizado" },
            ]}
            {...register("status")}
          />
          <TextareaField
            label="Motivo"
            hint="Registrado de forma imutável no AuditLog do atleta."
            error={errors.reason?.message}
            {...register("reason")}
          />
          {errors.root && (
            <p className="athlete-detail__error" role="alert">
              {errors.root.message}
            </p>
          )}
          <div className="pc-modal__actions">
            <Button
              type="button"
              variant="ghost"
              onClick={closeStatusModal}
            >
              Cancelar
            </Button>
            <Button type="submit" loading={changeStatus.isPending}>
              Confirmar
            </Button>
          </div>
        </form>
      </Modal>
    </AppShell>
  );
}
