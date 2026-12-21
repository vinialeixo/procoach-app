import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Link } from "react-router-dom";
import { AuthLayout } from "@/components/ui/AuthLayout";
import { Field } from "@/components/ui/Field";
import { Button } from "@/components/ui/Button";
import { StateMessage } from "@/components/ui/StateMessage";
import { useForgotPassword } from "@/lib/auth";
import "./LoginPage.css";

const forgotPasswordSchema = z.object({
  email: z
    .string()
    .trim()
    .min(1, "Informe seu e-mail")
    .email("Informe um e-mail válido"),
});

type ForgotPasswordForm = z.infer<typeof forgotPasswordSchema>;

export function ForgotPasswordPage() {
  const [serverError, setServerError] = useState<string | null>(null);
  const [submittedMessage, setSubmittedMessage] = useState<string | null>(null);
  const mutation = useForgotPassword();

  const form = useForm<ForgotPasswordForm>({
    resolver: zodResolver(forgotPasswordSchema),
  });

  async function onSubmit(values: ForgotPasswordForm) {
    setServerError(null);
    try {
      const result = await mutation.mutateAsync(values.email);
      setSubmittedMessage(result.message);
    } catch (error) {
      if (!(error as { response?: unknown }).response) {
        setServerError(
          "Não foi possível conectar ao servidor. Tente novamente."
        );
        return;
      }
      const status = (error as { response?: { status?: number } }).response?.status;
      if (status === 429) {
        setServerError(
          "Muitas tentativas em sequência. Aguarde alguns instantes e tente novamente."
        );
        return;
      }
      setServerError(
        "Não foi possível processar sua solicitação. Verifique o e-mail e tente novamente."
      );
    }
  }

  return (
    <AuthLayout>
      <h1 className="login-page__title">Esqueci minha senha</h1>
      <p className="login-page__subtitle">
        Informe o e-mail da sua conta para receber um link de redefinição de senha.
      </p>

      {submittedMessage ? (
        <div style={{ display: "flex", flexDirection: "column", gap: "var(--space-4)" }}>
          <StateMessage
            kind="success"
            title="Solicitação enviada"
            description={submittedMessage}
          />
          <p className="login-page__register-link">
            <Link to="/login">Voltar para o login</Link>
          </p>
        </div>
      ) : (
        <form
          className="login-page__form"
          onSubmit={form.handleSubmit(onSubmit)}
          noValidate
        >
          <Field
            label="E-mail"
            type="email"
            autoComplete="email"
            error={form.formState.errors.email?.message}
            {...form.register("email")}
          />

          {serverError && (
            <p className="login-page__server-error" role="alert">
              {serverError}
            </p>
          )}

          <Button type="submit" loading={mutation.isPending}>
            Enviar link de recuperação
          </Button>

          <p className="login-page__register-link">
            <Link to="/login">Voltar para o login</Link>
          </p>
        </form>
      )}
    </AuthLayout>
  );
}
