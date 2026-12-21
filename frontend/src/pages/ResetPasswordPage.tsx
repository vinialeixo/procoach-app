import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Link, useSearchParams } from "react-router-dom";
import { AuthLayout } from "@/components/ui/AuthLayout";
import { Field } from "@/components/ui/Field";
import { Button } from "@/components/ui/Button";
import { StateMessage } from "@/components/ui/StateMessage";
import { useResetPassword } from "@/lib/auth";
import "./LoginPage.css";

const resetPasswordSchema = z
  .object({
    token: z.string().trim().min(1, "Informe o token de recuperação"),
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

type ResetPasswordForm = z.infer<typeof resetPasswordSchema>;

export function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  const initialToken = searchParams.get("token") ?? "";
  const [serverError, setServerError] = useState<string | null>(null);
  const [completed, setCompleted] = useState(false);
  const mutation = useResetPassword();

  const form = useForm<ResetPasswordForm>({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: {
      token: initialToken,
      newPassword: "",
      confirmPassword: "",
    },
  });

  async function onSubmit(values: ResetPasswordForm) {
    setServerError(null);
    try {
      await mutation.mutateAsync({
        token: values.token,
        newPassword: values.newPassword,
      });
      setCompleted(true);
    } catch (error) {
      const response = (error as {
        response?: { status?: number; data?: { code?: string; message?: string } };
      }).response;
      if (!response) {
        setServerError(
          "Não foi possível conectar ao servidor. Tente novamente."
        );
        return;
      }
      if (response.data?.code === "INVALID_PASSWORD_RESET_TOKEN") {
        setServerError(
          "Este link de recuperação é inválido ou expirou. Solicite um novo link."
        );
        return;
      }
      if (response.data?.code === "INVALID_PASSWORD") {
        setServerError(
          response.data.message ?? "Senha inválida: use de 8 a 72 caracteres."
        );
        return;
      }
      setServerError(
        "Não foi possível redefinir sua senha. Tente novamente."
      );
    }
  }

  return (
    <AuthLayout>
      <h1 className="login-page__title">Redefinir senha</h1>
      <p className="login-page__subtitle">
        Defina uma nova senha para voltar a acessar sua conta ProCoach.
      </p>

      {completed ? (
        <div style={{ display: "flex", flexDirection: "column", gap: "var(--space-4)" }}>
          <StateMessage
            kind="success"
            title="Senha redefinida"
            description="Sua nova senha já está ativa. Faça login para continuar."
          />
          <p className="login-page__register-link">
            <Link to="/login">Ir para o login</Link>
          </p>
        </div>
      ) : (
        <form
          className="login-page__form"
          onSubmit={form.handleSubmit(onSubmit)}
          noValidate
        >
          {!initialToken && (
            <Field
              label="Token de recuperação"
              type="text"
              autoComplete="one-time-code"
              error={form.formState.errors.token?.message}
              {...form.register("token")}
            />
          )}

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
            <p className="login-page__server-error" role="alert">
              {serverError}
            </p>
          )}

          <Button type="submit" loading={mutation.isPending}>
            Salvar nova senha
          </Button>

          <p className="login-page__register-link">
            <Link to="/esqueci-senha">Solicitar novo link</Link>
            {" · "}
            <Link to="/login">Voltar para o login</Link>
          </p>
        </form>
      )}
    </AuthLayout>
  );
}
