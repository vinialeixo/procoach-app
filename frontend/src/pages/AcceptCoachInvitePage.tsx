import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Link, useNavigate, useParams } from "react-router-dom";
import { AuthLayout } from "@/components/ui/AuthLayout";
import { Field } from "@/components/ui/Field";
import { Button } from "@/components/ui/Button";
import { StateMessage } from "@/components/ui/StateMessage";
import {
  useAcceptCoachInvite,
  useCoachInvitePreview,
} from "@/lib/coach-invites";
import { formatInviteExpiration } from "@/lib/invites";
import "./LoginPage.css";

// Convite do coach (primeira credencial) — público: o token do convite é a
// credencial. O coach confere nome/e-mail/validade, define a própria senha e
// já entra autenticado no painel do coach. Não há cadastro público de coach.

const schema = z
  .object({
    password: z
      .string()
      .min(8, "A senha precisa ter ao menos 8 caracteres")
      .max(72, "A senha pode ter no máximo 72 caracteres"),
    confirm: z.string().min(1, "Repita a senha"),
  })
  .refine((values) => values.password === values.confirm, {
    path: ["confirm"],
    message: "As senhas não conferem",
  });

type FormValues = z.infer<typeof schema>;

export function AcceptCoachInvitePage() {
  const { token = "" } = useParams();
  const navigate = useNavigate();
  const [serverError, setServerError] = useState<string | null>(null);

  const preview = useCoachInvitePreview(token);
  const accept = useAcceptCoachInvite(token);
  const form = useForm<FormValues>({ resolver: zodResolver(schema) });

  async function onSubmit(values: FormValues) {
    setServerError(null);
    try {
      await accept.mutateAsync(values.password);
      navigate("/coach", { replace: true });
    } catch (error) {
      const status = (error as { response?: { status?: number } }).response?.status;
      if (status === 404) {
        setServerError(
          "Este convite expirou ou já foi usado. Peça um novo link ao administrador."
        );
      } else if (status === 400) {
        setServerError(
          "Senha inválida: use de 8 a 72 caracteres e não repita a senha padrão."
        );
      } else if (!status) {
        setServerError("Não foi possível conectar ao servidor. Tente novamente.");
      } else {
        setServerError("Não foi possível aceitar o convite. Tente novamente.");
      }
    }
  }

  if (preview.isLoading) {
    return (
      <AuthLayout>
        <p className="login-page__subtitle" role="status">
          Verificando convite…
        </p>
      </AuthLayout>
    );
  }

  if (preview.isError || !preview.data) {
    return (
      <AuthLayout>
        <h1 className="login-page__title">Convite inválido</h1>
        <p className="login-page__subtitle">
          Este link expirou ou já foi usado. Peça um novo convite ao administrador.
        </p>
        <p className="login-page__register-link">
          Já tem acesso? <Link to="/login">Entrar</Link>
        </p>
      </AuthLayout>
    );
  }

  const { coachName, email, expiresAt } = preview.data;

  return (
    <AuthLayout>
      <h1 className="login-page__title">Olá, {coachName}</h1>
      <p className="login-page__subtitle">
        Você foi convidado para administrar seus atletas no ProCoach. Defina uma
        senha para ativar seu acesso de coach.
      </p>

      <div style={{ marginBottom: "var(--space-4)" }}>
        <StateMessage
          kind="info"
          title="Convite de coach"
          description={`Válido até ${formatInviteExpiration(expiresAt)}. Este link só pode ser usado uma vez.`}
        />
      </div>

      <form
        className="login-page__form"
        onSubmit={form.handleSubmit(onSubmit)}
        noValidate
      >
        <Field label="E-mail do convite" type="email" value={email} readOnly />
        <Field
          label="Senha"
          type="password"
          autoComplete="new-password"
          hint="Use de 8 a 72 caracteres."
          error={form.formState.errors.password?.message}
          {...form.register("password")}
        />
        <Field
          label="Repita a senha"
          type="password"
          autoComplete="new-password"
          error={form.formState.errors.confirm?.message}
          {...form.register("confirm")}
        />

        {serverError && (
          <p className="login-page__server-error" role="alert">
            {serverError}
          </p>
        )}

        <Button type="submit" loading={accept.isPending}>
          Criar meu acesso de coach
        </Button>
      </form>
    </AuthLayout>
  );
}
