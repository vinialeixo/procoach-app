import { useMemo, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { AppShell } from "@/layouts/AppShell";
import { Button } from "@/components/ui/Button";
import { ButtonLink } from "@/components/ui/ButtonLink";
import { DataTable, type Column } from "@/components/ui/DataTable";
import { Modal } from "@/components/ui/Modal";
import { StateMessage } from "@/components/ui/StateMessage";
import { CoachAccessBadge, StatusBadge } from "@/components/ui/StatusBadge";
import { TextareaField } from "@/components/ui/TextareaField";
import { ADMIN_NAV } from "@/lib/admin-nav";
import {
  coachInviteUrl,
  useAdminCoach,
  useAdminCoachAthletes,
  useChangeCoachStatus,
  useResendCoachInvite,
  useRevokeCoachInvite,
  type AdminAthlete,
  type CoachInvitePayload,
  type CoachStatus,
} from "@/lib/admin";
import { GOAL_LABEL, type Goal } from "@/lib/athletes";
import "./AdminPages.css";

type StatusAction = {
  target: CoachStatus;
  title: string;
  description: string;
  confirmLabel: string;
};

const SUSPEND_ACTION: StatusAction = {
  target: "SUSPENDED",
  title: "Suspender coach",
  description:
    "O coach perde o acesso e não consegue entrar nem renovar a sessão. Atletas e histórico são preservados.",
  confirmLabel: "Suspender coach",
};

const REACTIVATE_ACTION: StatusAction = {
  target: "ACTIVE",
  title: "Reativar coach",
  description: "O coach volta a acessar a plataforma e a carteira de atletas.",
  confirmLabel: "Reativar coach",
};

const ARCHIVE_ACTION: StatusAction = {
  target: "CANCELLED",
  title: "Arquivar coach",
  description:
    "O arquivamento é uma exclusão lógica: o coach sai da lista padrão, mas o histórico permanece auditável. O acesso é encerrado definitivamente.",
  confirmLabel: "Arquivar coach",
};

const reasonSchema = z.object({
  reason: z
    .string()
    .trim()
    .min(3, "Informe o motivo da alteração de status")
    .max(500, "O motivo deve ter no máximo 500 caracteres"),
});

type ReasonForm = z.infer<typeof reasonSchema>;

type ApiError = {
  status?: number;
  code?: string;
  activeAthletes?: number;
  message?: string;
};

function readError(error: unknown): ApiError {
  const response = (
    error as {
      response?: {
        status?: number;
        data?: { code?: string; activeAthletes?: number; error?: string; message?: string };
      };
    }
  )?.response;

  return {
    status: response?.status,
    code: response?.data?.code,
    activeAthletes: response?.data?.activeAthletes,
    message: response?.data?.error ?? response?.data?.message,
  };
}

function formatDate(value: string): string {
  return new Date(value).toLocaleDateString("pt-BR");
}

export function AdminCoachDetailPage() {
  const { coachId } = useParams<{ coachId: string }>();
  const navigate = useNavigate();

  const {
    data: coach,
    isLoading,
    isError,
    error,
    refetch,
  } = useAdminCoach(coachId);
  const {
    data: athletes,
    isLoading: loadingAthletes,
    isError: errorAthletes,
    refetch: refetchAthletes,
  } = useAdminCoachAthletes(coachId);

  const changeStatus = useChangeCoachStatus(coachId ?? "");
  const resendInvite = useResendCoachInvite();
  const revokeInvite = useRevokeCoachInvite(coachId ?? "");

  const [statusAction, setStatusAction] = useState<StatusAction | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const [resendOpen, setResendOpen] = useState(false);
  const [resentInvite, setResentInvite] = useState<CoachInvitePayload | null>(null);
  const [copied, setCopied] = useState(false);
  const [revokeOpen, setRevokeOpen] = useState(false);
  const [inviteError, setInviteError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<ReasonForm>({
    resolver: zodResolver(reasonSchema),
    defaultValues: { reason: "" },
  });

  const columns: Column<AdminAthlete>[] = useMemo(
    () => [
      {
        key: "name",
        header: "Atleta",
        render: (athlete) => (
          <span className="admin-cell-primary">{athlete.name}</span>
        ),
      },
      {
        key: "status",
        header: "Status",
        render: (athlete) => <StatusBadge status={athlete.status} />,
      },
      {
        key: "goal",
        header: "Objetivo",
        render: (athlete) => (
          <span>{GOAL_LABEL[athlete.goal as Goal] ?? athlete.goal}</span>
        ),
      },
      {
        key: "access",
        header: "Acesso",
        render: (athlete) => <StatusBadge status={athlete.accessStatus} />,
      },
      {
        key: "createdAt",
        header: "Desde",
        render: (athlete) => (
          <span className="admin-cell-mono">{formatDate(athlete.createdAt)}</span>
        ),
      },
    ],
    []
  );

  function openStatusAction(action: StatusAction) {
    setStatusError(null);
    setFeedback(null);
    reset({ reason: "" });
    setStatusAction(action);
  }

  function closeStatusAction() {
    if (changeStatus.isPending) return;
    setStatusAction(null);
    setStatusError(null);
    changeStatus.reset();
  }

  async function submitStatus(values: ReasonForm) {
    if (!statusAction) return;
    setStatusError(null);

    try {
      await changeStatus.mutateAsync({
        status: statusAction.target,
        reason: values.reason.trim(),
      });

      const name = coach?.name ?? "Coach";
      if (statusAction.target === "CANCELLED") {
        setStatusAction(null);
        navigate("/admin/coaches?includeArchived=true");
        return;
      }

      setStatusAction(null);
      setFeedback(
        statusAction.target === "SUSPENDED"
          ? `${name} foi suspenso. O acesso está bloqueado.`
          : `${name} foi reativado e já pode acessar a plataforma.`
      );
    } catch (error) {
      const apiError = readError(error);
      if (apiError.code === "COACH_HAS_ACTIVE_ATHLETES") {
        const count = apiError.activeAthletes ?? coach?.activeAthleteCount ?? 0;
        setStatusError(
          `Não é possível arquivar este coach: há ${count} atleta(s) ativo(s) na carteira. Encerre ou transfira os atletas ativos antes de arquivar.`
        );
        return;
      }
      if (apiError.code === "INVALID_COACH_STATUS_TRANSITION") {
        setStatusError(
          "Esta transição de status não é permitida. Atualize a página e tente novamente."
        );
        return;
      }
      setStatusError(apiError.message ?? "Não foi possível alterar o status do coach.");
    }
  }

  function closeResend() {
    setResendOpen(false);
    setResentInvite(null);
    setCopied(false);
    setInviteError(null);
    resendInvite.reset();
  }

  async function confirmResend() {
    if (!coachId) return;
    setInviteError(null);
    try {
      const invite = await resendInvite.mutateAsync(coachId);
      setResentInvite(invite);
      setCopied(false);
    } catch (error) {
      const apiError = readError(error);
      setInviteError(
        apiError.code === "INVITE_NOT_PENDING"
          ? "O coach não possui mais um convite pendente. Atualize a página."
          : apiError.message ?? "Não foi possível reenviar o convite."
      );
    }
  }

  async function copyInviteLink() {
    if (!resentInvite) return;
    try {
      await navigator.clipboard.writeText(coachInviteUrl(resentInvite.token));
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }

  function closeRevoke() {
    setRevokeOpen(false);
    setInviteError(null);
    revokeInvite.reset();
  }

  async function confirmRevoke() {
    setInviteError(null);
    try {
      await revokeInvite.mutateAsync();
      setRevokeOpen(false);
      setFeedback("Convite revogado. O coach não conseguirá mais ativar o acesso com o link anterior.");
    } catch (error) {
      const apiError = readError(error);
      setInviteError(
        apiError.code === "INVITE_NOT_PENDING"
          ? "O coach não possui mais um convite pendente. Atualize a página."
          : apiError.message ?? "Não foi possível revogar o convite."
      );
    }
  }

  if (!coachId) {
    return (
      <AppShell navItems={ADMIN_NAV}>
        <StateMessage
          kind="error"
          title="Coach inválido"
          description="A rota não informou um identificador de coach."
          actions={<ButtonLink to="/admin/coaches">Voltar para coaches</ButtonLink>}
        />
      </AppShell>
    );
  }

  if (isLoading) {
    return (
      <AppShell navItems={ADMIN_NAV}>
        <StateMessage
          kind="info"
          title="Carregando coach…"
          description="Buscando os dados do coach e a carteira de atletas."
        />
      </AppShell>
    );
  }

  if (isError || !coach) {
    const notFound = readError(error).status === 404;
    return (
      <AppShell navItems={ADMIN_NAV}>
        <StateMessage
          kind="error"
          title={notFound ? "Coach não encontrado ou arquivado" : "Erro ao carregar o coach"}
          description={
            notFound
              ? "Este coach não está disponível no painel. Ele pode ter sido arquivado."
              : "Não foi possível consultar os dados deste coach."
          }
          onRetry={notFound ? undefined : () => void refetch()}
          actions={
            <ButtonLink to="/admin/coaches" variant="ghost">
              Voltar para coaches
            </ButtonLink>
          }
        />
      </AppShell>
    );
  }

  return (
    <AppShell
      navItems={ADMIN_NAV}
      headerActions={
        <ButtonLink to="/admin/alterar-senha" variant="ghost">
          Alterar senha
        </ButtonLink>
      }
    >
      <Link className="admin-back-link" to="/admin/coaches">
        ← Coaches
      </Link>

      <header className="admin-page__header">
        <div>
          <h1>{coach.name}</h1>
          <p className="admin-cell-mono">{coach.email}</p>
          <div className="admin-detail__badges">
            <StatusBadge status={coach.status} />
            <CoachAccessBadge
              accessStatus={coach.accessStatus}
              inviteExpiresAt={coach.inviteExpiresAt}
            />
            <span className="admin-cell-mono">Criado em {formatDate(coach.createdAt)}</span>
          </div>
        </div>

        <div className="admin-detail__actions">
          {coach.accessStatus === "INVITE_PENDING" && (
            <>
              <Button
                type="button"
                variant="ghost"
                fullWidth={false}
                onClick={() => {
                  setInviteError(null);
                  setResendOpen(true);
                }}
              >
                Reenviar convite
              </Button>
              <Button
                type="button"
                variant="ghost"
                fullWidth={false}
                onClick={() => {
                  setInviteError(null);
                  setRevokeOpen(true);
                }}
              >
                Revogar convite
              </Button>
            </>
          )}
          {coach.status === "ACTIVE" && (
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={() => openStatusAction(SUSPEND_ACTION)}
            >
              Suspender
            </Button>
          )}
          {coach.status === "SUSPENDED" && (
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={() => openStatusAction(REACTIVATE_ACTION)}
            >
              Reativar
            </Button>
          )}
          {coach.status !== "CANCELLED" && (
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={() => openStatusAction(ARCHIVE_ACTION)}
            >
              Arquivar
            </Button>
          )}
        </div>
      </header>

      {feedback && (
        <div style={{ marginTop: "var(--space-4)" }}>
          <StateMessage kind="success" title={feedback} />
        </div>
      )}

      <section className="admin-kpi-grid" aria-label="Atletas por status">
        <div className="admin-kpi-card">
          <span className="admin-kpi-card__label">Atletas ativos</span>
          <strong className="admin-kpi-card__value">{coach.activeAthleteCount}</strong>
          <span className="admin-kpi-card__meta">{coach.athleteCount} na carteira</span>
        </div>
        <div className="admin-kpi-card">
          <span className="admin-kpi-card__label">Pausados</span>
          <strong className="admin-kpi-card__value">{coach.pausedAthleteCount}</strong>
          <span className="admin-kpi-card__meta">Acompanhamento suspenso</span>
        </div>
        <div className="admin-kpi-card">
          <span className="admin-kpi-card__label">Finalizados</span>
          <strong className="admin-kpi-card__value">{coach.finishedAthleteCount}</strong>
          <span className="admin-kpi-card__meta">Ciclos encerrados</span>
        </div>
      </section>

      <section className="admin-panel" aria-label="Atletas da carteira">
        <div className="admin-panel__head">
          <h2>Atletas da carteira</h2>
          <span className="admin-cell-mono">
            Visão operacional — sem conteúdo clínico
          </span>
        </div>

        {loadingAthletes ? (
          <StateMessage
            kind="info"
            title="Carregando atletas…"
            description="Buscando a carteira operacional deste coach."
          />
        ) : errorAthletes ? (
          <StateMessage
            kind="error"
            title="Erro ao carregar atletas"
            description="Não foi possível consultar a carteira deste coach."
            onRetry={() => void refetchAthletes()}
          />
        ) : !athletes || athletes.length === 0 ? (
          <StateMessage
            kind="info"
            title="Nenhum atleta na carteira"
            description="Este coach ainda não possui atletas vinculados."
          />
        ) : (
          <DataTable
            rows={athletes}
            columns={columns}
            rowKey={(athlete) => athlete.athleteId}
            caption={`Atletas de ${coach.name}`}
          />
        )}
      </section>

      <Modal
        open={Boolean(statusAction)}
        title={statusAction?.title ?? "Alterar status do coach"}
        onClose={closeStatusAction}
      >
        <form className="pc-modal__body" onSubmit={handleSubmit(submitStatus)} noValidate>
          <p style={{ margin: 0, fontSize: "var(--text-sm)" }}>
            {statusAction?.description}
          </p>
          <p style={{ margin: 0, fontSize: "var(--text-sm)" }}>
            Coach: <strong>{coach.name}</strong>
          </p>

          <TextareaField
            label="Motivo"
            rows={4}
            placeholder="Descreva o motivo desta alteração (obrigatório)."
            error={errors.reason?.message}
            {...register("reason")}
          />

          {statusError && (
            <p className="admin-modal__error" role="alert">
              {statusError}
            </p>
          )}

          <div className="pc-modal__actions">
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={closeStatusAction}
            >
              Cancelar
            </Button>
            <Button type="submit" fullWidth={false} loading={changeStatus.isPending}>
              {statusAction?.confirmLabel ?? "Confirmar"}
            </Button>
          </div>
        </form>
      </Modal>

      <Modal
        open={resendOpen}
        title={resentInvite ? "Novo link de convite gerado" : "Reenviar convite do coach"}
        onClose={closeResend}
      >
        {resentInvite ? (
          <div className="pc-modal__body">
            <StateMessage
              kind="warning"
              title="Copie este link agora"
              description="O convite anterior foi revogado. Este link é exibido uma única vez e vale por 7 dias."
            />
            <div className="admin-invite-box">
              <input
                type="text"
                readOnly
                aria-label="Novo link de convite"
                value={coachInviteUrl(resentInvite.token)}
              />
              <Button
                type="button"
                fullWidth={false}
                className="admin-copy-btn"
                onClick={() => void copyInviteLink()}
              >
                {copied ? "Link copiado" : "Copiar link"}
              </Button>
            </div>
            <div className="pc-modal__actions">
              <Button type="button" variant="ghost" fullWidth={false} onClick={closeResend}>
                Fechar
              </Button>
            </div>
          </div>
        ) : (
          <div className="pc-modal__body">
            <p style={{ margin: 0, fontSize: "var(--text-sm)" }}>
              Reenviar o convite para <strong>{coach.name}</strong> revogará o link anterior
              e gerará um novo token válido por 7 dias.
            </p>
            {inviteError && (
              <p className="admin-modal__error" role="alert">
                {inviteError}
              </p>
            )}
            <div className="pc-modal__actions">
              <Button type="button" variant="ghost" fullWidth={false} onClick={closeResend}>
                Cancelar
              </Button>
              <Button
                type="button"
                fullWidth={false}
                loading={resendInvite.isPending}
                onClick={() => void confirmResend()}
              >
                Confirmar reenvio
              </Button>
            </div>
          </div>
        )}
      </Modal>

      <Modal open={revokeOpen} title="Revogar convite do coach" onClose={closeRevoke}>
        <div className="pc-modal__body">
          <p style={{ margin: 0, fontSize: "var(--text-sm)" }}>
            Revogar o convite de <strong>{coach.name}</strong> invalida o link pendente
            imediatamente. Você poderá emitir um novo convite depois.
          </p>
          {inviteError && (
            <p className="admin-modal__error" role="alert">
              {inviteError}
            </p>
          )}
          <div className="pc-modal__actions">
            <Button type="button" variant="ghost" fullWidth={false} onClick={closeRevoke}>
              Cancelar
            </Button>
            <Button
              type="button"
              fullWidth={false}
              loading={revokeInvite.isPending}
              onClick={() => void confirmRevoke()}
            >
              Confirmar revogação
            </Button>
          </div>
        </div>
      </Modal>
    </AppShell>
  );
}
