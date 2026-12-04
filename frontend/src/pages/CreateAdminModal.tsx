import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Modal } from "@/components/ui/Modal";
import { Field } from "@/components/ui/Field";
import { Button } from "@/components/ui/Button";
import { StateMessage } from "@/components/ui/StateMessage";
import { useCreateAdmin, type AdminAccount } from "@/lib/admin";

const schema = z
  .object({
    username: z.string().trim().min(1, "Informe o usuário de login"),
    email: z.string().trim().min(1, "Informe o e-mail").email("E-mail inválido"),
    password: z
      .string()
      .min(8, "A senha deve ter ao menos 8 caracteres")
      .max(72, "A senha pode ter no máximo 72 caracteres"),
    confirmPassword: z.string().min(1, "Confirme a senha inicial"),
  })
  .refine((values) => values.password === values.confirmPassword, {
    message: "As senhas não conferem",
    path: ["confirmPassword"],
  });

type FormValues = z.infer<typeof schema>;

type Props = {
  open: boolean;
  onClose: () => void;
};

export function CreateAdminModal({ open, onClose }: Props) {
  const createAdmin = useCreateAdmin();
  const [created, setCreated] = useState<AdminAccount | null>(null);

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { username: "", email: "", password: "", confirmPassword: "" },
  });

  function close() {
    setCreated(null);
    createAdmin.reset();
    reset();
    onClose();
  }

  async function onSubmit(values: FormValues) {
    try {
      const response = await createAdmin.mutateAsync({
        username: values.username,
        email: values.email,
        password: values.password,
      });
      setCreated(response);
    } catch (error) {
      const status = (error as { response?: { status?: number } })?.response?.status;
      const code = (error as { response?: { data?: { code?: string } } })
        ?.response?.data?.code;
      if (status === 409 && code === "USERNAME_IN_USE") {
        setError("username", { message: "Este usuário já está em uso." });
        return;
      }
      if (status === 409 && code === "EMAIL_IN_USE") {
        setError("email", { message: "Este e-mail já está cadastrado." });
        return;
      }
      if (status === 400 && code === "INVALID_PASSWORD") {
        setError("password", {
          message: "Senha inválida: use de 8 a 72 caracteres e não repita a senha padrão.",
        });
        return;
      }
      setError("root", {
        message: "Não foi possível criar o administrador. Tente novamente.",
      });
    }
  }

  return (
    <Modal
      open={open}
      title={created ? "Administrador criado" : "Novo administrador"}
      onClose={close}
    >
      {created ? (
        <div className="pc-modal__body">
          <StateMessage
            kind="success"
            title="Conta administrativa criada"
            description="No primeiro login, o novo admin deverá definir uma senha própria antes de acessar o painel."
          />
          <div>
            <div className="admin-cell-primary">{created.username}</div>
            <div className="admin-cell-mono">{created.email}</div>
          </div>
          <div className="pc-modal__actions">
            <Button type="button" variant="ghost" fullWidth={false} onClick={close}>
              Fechar
            </Button>
          </div>
        </div>
      ) : (
        <form className="pc-modal__body" onSubmit={handleSubmit(onSubmit)} noValidate>
          <p style={{ margin: 0, fontSize: "var(--text-sm)", color: "var(--color-ink-muted)" }}>
            A conta é criada habilitada, mas exige a troca da senha inicial no primeiro
            acesso. A senha não é exibida novamente depois desta criação.
          </p>

          <Field
            label="Usuário"
            type="text"
            autoComplete="off"
            error={errors.username?.message}
            {...register("username")}
          />
          <Field
            label="E-mail"
            type="email"
            autoComplete="off"
            error={errors.email?.message}
            {...register("email")}
          />
          <Field
            label="Senha inicial"
            type="password"
            autoComplete="new-password"
            hint="Use de 8 a 72 caracteres."
            error={errors.password?.message}
            {...register("password")}
          />
          <Field
            label="Confirmar senha inicial"
            type="password"
            autoComplete="new-password"
            error={errors.confirmPassword?.message}
            {...register("confirmPassword")}
          />

          {errors.root && (
            <p className="admin-modal__error" role="alert">
              {errors.root.message}
            </p>
          )}

          <div className="pc-modal__actions">
            <Button type="button" variant="ghost" fullWidth={false} onClick={close}>
              Cancelar
            </Button>
            <Button type="submit" fullWidth={false} loading={createAdmin.isPending}>
              Criar administrador
            </Button>
          </div>
        </form>
      )}
    </Modal>
  );
}
