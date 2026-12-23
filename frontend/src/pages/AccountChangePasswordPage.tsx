import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useNavigate } from "react-router-dom";
import { AppShell } from "@/layouts/AppShell";
import { Field } from "@/components/ui/Field";
import { Button } from "@/components/ui/Button";
import { StateMessage } from "@/components/ui/StateMessage";
import { ADMIN_NAV } from "@/lib/admin-nav";
import { ATHLETE_NAV } from "@/lib/athlete-nav";
import { COACH_NAV } from "@/lib/coach-nav";
import { getRole, homeForRole, useChangePassword } from "@/lib/auth";

const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, "Informe sua senha atual"),
    newPassword: z
      .string()
      .min(8, "A nova senha deve ter pelo menos 8 caracteres")
      .max(72, "A nova senha deve ter no máximo 72 caracteres"),
    confirmPassword: z.string().min(1, "Confirme a nova senha"),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    message: "As senhas não conferem",
    path: ["confirmPassword"],
  });

type ChangePasswordForm = z.infer<typeof changePasswordSchema>;

export function AccountChangePasswordPage() {
  const navigate = useNavigate();
  const role = getRole();
  const navItems =
    role === "ADMIN" ? ADMIN_NAV : role === "ATHLETE" ? ATHLETE_NAV : COACH_NAV;

  const [serverError, setServerError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const mutation = useChangePassword();

  const form = useForm<ChangePasswordForm>({
    resolver: zodResolver(changePasswordSchema),
  });

  async function onSubmit(values: ChangePasswordForm) {
    setServerError(null);
    setSaved(false);
    try {
      await mutation.mutateAsync({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      });
      setSaved(true);
      form.reset();
    } catch (error) {
      const data = (error as {
        response?: { data?: { code?: string; message?: string } };
      })?.response?.data;
      if (data?.code === "INVALID_PASSWORD") {
        setServerError(
          data.message ?? "Senha atual incorreta ou nova senha inválida."
        );
        return;
      }
      setServerError("Não foi possível alterar a senha. Tente novamente.");
    }
  }

  return (
    <AppShell navItems={navItems}>
      <div
        style={{
          width: "100%",
          maxWidth: 440,
          display: "flex",
          flexDirection: "column",
          gap: "var(--space-4)",
        }}
      >
        <div>
          <h1>Alterar senha</h1>
          <p
            style={{
              marginTop: "var(--space-1)",
              color: "var(--color-ink-muted)",
            }}
          >
            Atualize a senha da sua conta. Sessões anteriores serão encerradas
            por segurança.
          </p>
        </div>

        {saved && (
          <StateMessage
            kind="success"
            title="Senha atualizada"
            description="Sua nova senha já está em vigor."
          />
        )}

        <form
          onSubmit={form.handleSubmit(onSubmit)}
          noValidate
          style={{
            display: "flex",
            flexDirection: "column",
            gap: "var(--space-4)",
          }}
        >
          <Field
            label="Senha atual"
            type="password"
            autoComplete="current-password"
            error={form.formState.errors.currentPassword?.message}
            {...form.register("currentPassword")}
          />
          <Field
            label="Nova senha"
            type="password"
            autoComplete="new-password"
            error={form.formState.errors.newPassword?.message}
            {...form.register("newPassword")}
          />
          <Field
            label="Confirmar nova senha"
            type="password"
            autoComplete="new-password"
            error={form.formState.errors.confirmPassword?.message}
            {...form.register("confirmPassword")}
          />

          {serverError && (
            <p
              role="alert"
              style={{
                color: "var(--color-danger)",
                margin: 0,
                fontSize: "var(--text-sm)",
              }}
            >
              {serverError}
            </p>
          )}

          <div
            style={{
              display: "flex",
              gap: "var(--space-3)",
              flexWrap: "wrap",
            }}
          >
            <Button type="submit" loading={mutation.isPending}>
              Salvar nova senha
            </Button>
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={() => {
                if (window.history.length > 1) {
                  navigate(-1);
                } else {
                  navigate(homeForRole(role), { replace: true });
                }
              }}
            >
              Voltar
            </Button>
          </div>
        </form>
      </div>
    </AppShell>
  );
}
