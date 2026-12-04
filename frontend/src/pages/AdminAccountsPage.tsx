import { useMemo, useState } from "react";
import { AppShell } from "@/layouts/AppShell";
import { Button } from "@/components/ui/Button";
import { ButtonLink } from "@/components/ui/ButtonLink";
import { DataTable, type Column } from "@/components/ui/DataTable";
import { Field } from "@/components/ui/Field";
import { Modal } from "@/components/ui/Modal";
import { StateMessage } from "@/components/ui/StateMessage";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { ADMIN_NAV } from "@/lib/admin-nav";
import {
  useAdminAccounts,
  useResetAdminPassword,
  type AdminAccount,
} from "@/lib/admin";
import { getCurrentUserId } from "@/lib/auth";
import { CreateAdminModal } from "./CreateAdminModal";
import "./AdminPages.css";

type ResetTarget = Pick<AdminAccount, "id" | "username" | "email">;

export function AdminAccountsPage() {
  const currentUserId = getCurrentUserId();
  const [createOpen, setCreateOpen] = useState(false);
  const [resetTarget, setResetTarget] = useState<ResetTarget | null>(null);
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [formError, setFormError] = useState<string | null>(null);
  const [resetSuccess, setResetSuccess] = useState<string | null>(null);

  const { data, isLoading, isError, refetch } = useAdminAccounts();
  const resetPassword = useResetAdminPassword();

  const admins = useMemo(() => data ?? [], [data]);

  function closeResetModal() {
    setResetTarget(null);
    setNewPassword("");
    setConfirmPassword("");
    setFormError(null);
    resetPassword.reset();
  }

  async function handleResetPassword() {
    if (!resetTarget) return;
    setFormError(null);
    if (newPassword.length < 8 || newPassword.length > 72) {
      setFormError("A nova senha deve ter entre 8 e 72 caracteres.");
      return;
    }
    if (newPassword !== confirmPassword) {
      setFormError("As senhas não conferem.");
      return;
    }
    try {
      await resetPassword.mutateAsync({
        userId: resetTarget.id,
        newPassword,
      });
      setResetSuccess(
        `Senha de ${resetTarget.username} resetada. Os refresh tokens antigos foram invalidados.`
      );
      closeResetModal();
    } catch (error) {
      const status = (error as { response?: { status?: number } })?.response?.status;
      const code = (error as { response?: { data?: { code?: string } } })
        ?.response?.data?.code;
      if (status === 400 && code === "SELF_PASSWORD_RESET_NOT_ALLOWED") {
        setFormError("Use a alteração da própria senha; o reset é exclusivo para outros admins.");
        return;
      }
      if (status === 400 && code === "INVALID_PASSWORD") {
        setFormError(
          "Senha inválida: use de 8 a 72 caracteres e não repita a senha padrão."
        );
        return;
      }
      setFormError("Não foi possível resetar a senha. Tente novamente.");
    }
  }

  const columns: Column<AdminAccount>[] = useMemo(
    () => [
      {
        key: "username",
        header: "Usuário",
        render: (admin) => (
          <div>
            <div className="admin-cell-primary">
              {admin.username}
              {admin.id === currentUserId ? " (você)" : ""}
            </div>
          </div>
        ),
      },
      {
        key: "email",
        header: "E-mail",
        render: (admin) => <span className="admin-cell-mono">{admin.email}</span>,
      },
      {
        key: "createdAt",
        header: "Criado em",
        render: (admin) => (
          <span className="admin-cell-mono">
            {new Date(admin.createdAt).toLocaleDateString("pt-BR")}
          </span>
        ),
      },
      {
        key: "password",
        header: "Senha",
        render: (admin) => (
          <StatusBadge
            status={
              admin.mustChangePassword ? "PASSWORD_CHANGE_PENDING" : "PASSWORD_SET"
            }
          />
        ),
      },
      {
        key: "actions",
        header: "Ações",
        render: (admin) =>
          admin.id === currentUserId ? (
            <ButtonLink to="/admin/alterar-senha" variant="ghost">
              Alterar minha senha
            </ButtonLink>
          ) : (
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={() => {
                setResetSuccess(null);
                setResetTarget(admin);
              }}
            >
              Resetar senha
            </Button>
          ),
      },
    ],
    [currentUserId]
  );

  return (
    <AppShell
      navItems={ADMIN_NAV}
      headerActions={
        <ButtonLink to="/admin/alterar-senha" variant="ghost">
          Alterar senha
        </ButtonLink>
      }
    >
      <header className="admin-page__header">
        <div>
          <h1>Administradores</h1>
          <p>
            Gerencie as contas com acesso administrativo. O reset de senha é
            exclusivo para outras contas.
          </p>
        </div>
        <Button type="button" fullWidth={false} onClick={() => setCreateOpen(true)}>
          Novo admin
        </Button>
      </header>

      {resetSuccess && (
        <div style={{ marginTop: "var(--space-4)" }}>
          <StateMessage
            kind="success"
            title="Senha resetada"
            description={resetSuccess}
          />
        </div>
      )}

      <div style={{ marginTop: "var(--space-5)" }}>
        {isLoading ? (
          <StateMessage
            kind="info"
            title="Carregando administradores…"
            description="Buscando as contas administrativas."
          />
        ) : isError ? (
          <StateMessage
            kind="error"
            title="Erro ao carregar administradores"
            description="Não foi possível consultar as contas administrativas."
            onRetry={() => void refetch()}
          />
        ) : (
          <DataTable
            rows={admins}
            columns={columns}
            rowKey={(admin) => admin.id}
            caption="Administradores"
            emptyMessage="Nenhum administrador cadastrado."
          />
        )}
      </div>

      <CreateAdminModal open={createOpen} onClose={() => setCreateOpen(false)} />

      <Modal
        open={Boolean(resetTarget)}
        title="Resetar senha do administrador"
        onClose={closeResetModal}
      >
        <div className="pc-modal__body">
          <p style={{ margin: 0, fontSize: "var(--text-sm)" }}>
            Defina uma nova senha para <strong>{resetTarget?.username}</strong> (
            {resetTarget?.email}). Os refresh tokens antigos dessa conta serão
            invalidados.
          </p>
          <Field
            label="Nova senha"
            type="password"
            autoComplete="new-password"
            hint="Use de 8 a 72 caracteres."
            value={newPassword}
            onChange={(event) => setNewPassword(event.target.value)}
          />
          <Field
            label="Confirmar nova senha"
            type="password"
            autoComplete="new-password"
            value={confirmPassword}
            onChange={(event) => setConfirmPassword(event.target.value)}
          />

          {formError && (
            <p className="admin-modal__error" role="alert">
              {formError}
            </p>
          )}

          <div className="pc-modal__actions">
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={closeResetModal}
            >
              Cancelar
            </Button>
            <Button
              type="button"
              fullWidth={false}
              loading={resetPassword.isPending}
              onClick={() => void handleResetPassword()}
            >
              Resetar senha
            </Button>
          </div>
        </div>
      </Modal>
    </AppShell>
  );
}
