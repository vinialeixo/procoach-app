import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { setupServer } from "msw/node";
import { handlers } from "@/mocks/handlers";
import { MOCK_ADMIN_CREDENTIALS, resetMockDb } from "@/mocks/db";
import { createMockJwt } from "@/mocks/jwt";
import { createQueryClient } from "@/lib/query-client";
import { AdminAccountsPage } from "./AdminAccountsPage";
import { ChangePasswordPage } from "./ChangePasswordPage";
import { AcceptCoachInvitePage } from "./AcceptCoachInvitePage";

const server = setupServer(...handlers);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  resetMockDb();
  localStorage.clear();
});
afterAll(() => server.close());

function loginAsAdmin(mustChangePassword = false) {
  localStorage.setItem(
    "procoach.token",
    createMockJwt({
      sub: MOCK_ADMIN_CREDENTIALS.id,
      role: "ADMIN",
      email: MOCK_ADMIN_CREDENTIALS.email,
      name: MOCK_ADMIN_CREDENTIALS.name,
      mustChangePassword,
    })
  );
  localStorage.setItem("procoach.refreshToken", "mock-refresh-admin");
}

function renderApp(initialEntry: string) {
  const client = createQueryClient();
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <Routes>
          <Route path="/admin/admins" element={<AdminAccountsPage />} />
          <Route path="/admin/alterar-senha" element={<ChangePasswordPage />} />
          <Route path="/admin" element={<div>Painel liberado</div>} />
          <Route path="/convite-coach/:token" element={<AcceptCoachInvitePage />} />
          <Route path="/coach" element={<div>Área do coach</div>} />
          <Route path="/login" element={<div>Tela de login</div>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe("AdminAccountsPage (T-110)", () => {
  beforeEach(() => loginAsAdmin());

  it("lista admins, esconde reset da própria conta e cria outro admin", async () => {
    const user = userEvent.setup();
    renderApp("/admin/admins");

    expect(await screen.findByText("admin (você)")).toBeInTheDocument();
    expect(screen.getByText("beatriz.admin")).toBeInTheDocument();
    // A única conta que pode ser resetada é a outra; a própria não aparece.
    expect(screen.getAllByRole("button", { name: "Resetar senha" })).toHaveLength(1);

    await user.click(screen.getByRole("button", { name: "Novo admin" }));
    await user.type(screen.getByLabelText("Usuário"), "carla.admin");
    await user.type(screen.getByLabelText("E-mail"), "carla.admin@procoach.local");
    await user.type(screen.getByLabelText("Senha inicial"), "senha-forte-123");
    await user.type(screen.getByLabelText("Confirmar senha inicial"), "senha-forte-123");
    await user.click(screen.getByRole("button", { name: "Criar administrador" }));

    expect(
      await screen.findByText("Conta administrativa criada")
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Fechar" }));

    await waitFor(() => {
      expect(screen.getByText("carla.admin")).toBeInTheDocument();
    });
  });

  it("reseta a senha de outro admin com confirmação", async () => {
    const user = userEvent.setup();
    renderApp("/admin/admins");

    await screen.findByText("beatriz.admin");
    await user.click(screen.getByRole("button", { name: "Resetar senha" }));

    const dialog = screen.getByRole("dialog");
    await user.type(within(dialog).getByLabelText("Nova senha"), "nova-senha-123");
    await user.type(
      within(dialog).getByLabelText("Confirmar nova senha"),
      "nova-senha-123"
    );
    await user.click(within(dialog).getByRole("button", { name: "Resetar senha" }));

    expect(await screen.findByText("Senha resetada")).toBeInTheDocument();
  });
});

describe("ChangePasswordPage (T-110)", () => {
  it("troca a própria senha, atualiza a sessão e libera o painel", async () => {
    loginAsAdmin(true);
    const user = userEvent.setup();
    renderApp("/admin/alterar-senha");

    expect(await screen.findByText("Defina sua nova senha")).toBeInTheDocument();
    await user.type(screen.getByLabelText("Senha atual"), "procoach");
    await user.type(screen.getByLabelText("Nova senha"), "minha-nova-senha");
    await user.type(screen.getByLabelText("Confirmar nova senha"), "minha-nova-senha");
    await user.click(
      screen.getByRole("button", { name: "Salvar senha e entrar no painel" })
    );

    expect(await screen.findByText("Painel liberado")).toBeInTheDocument();
  });
});

describe("AcceptCoachInvitePage (T-110)", () => {
  it("mostra o preview, aceita o convite e entra na área do coach", async () => {
    const user = userEvent.setup();
    renderApp("/convite-coach/mock-coach-invite-maria");

    expect(
      await screen.findByText("Olá, Maria Fernanda de Albuquerque Vasconcelos")
    ).toBeInTheDocument();
    expect(
      screen.getByDisplayValue("maria.albuquerque@alta-performance.com.br")
    ).toBeInTheDocument();

    await user.type(screen.getByLabelText("Senha"), "senha-coach-123");
    await user.type(screen.getByLabelText("Repita a senha"), "senha-coach-123");
    await user.click(screen.getByRole("button", { name: "Criar meu acesso de coach" }));

    expect(await screen.findByText("Área do coach")).toBeInTheDocument();
    expect(localStorage.getItem("procoach.token")).toBeTruthy();
  });

  it("mostra estado claro para convite inválido ou expirado", async () => {
    renderApp("/convite-coach/token-inexistente");

    expect(await screen.findByText("Convite inválido")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Entrar" })).toBeInTheDocument();
  });
});
