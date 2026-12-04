import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { setupServer } from "msw/node";
import { handlers } from "@/mocks/handlers";
import {
  MOCK_COACH_CREDENTIALS,
  resetMockDb,
} from "@/mocks/db";
import { createQueryClient } from "@/lib/query-client";
import { AdminCoachDetailPage } from "./AdminCoachDetailPage";

const server = setupServer(...handlers);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  resetMockDb();
});
afterAll(() => server.close());

const SUSPENDED_COACH_ID = "11111111-1111-4111-8111-111111111113";
const PENDING_INVITE_COACH_ID = "11111111-1111-4111-8111-111111111112";
const ARCHIVED_COACH_ID = "11111111-1111-4111-8111-111111111114";

function renderDetail(coachId: string) {
  const client = createQueryClient();
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/admin/coaches/${coachId}`]}>
        <Routes>
          <Route path="/admin/coaches/:coachId" element={<AdminCoachDetailPage />} />
          <Route path="/admin/coaches" element={<div>Lista de coaches</div>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe("AdminCoachDetailPage (T-109)", () => {
  it("loads the coach and operational roster without clinical content", async () => {
    renderDetail(MOCK_COACH_CREDENTIALS.id);

    expect(
      await screen.findByRole("heading", { name: "Vinícius Coach" })
    ).toBeInTheDocument();
    expect(screen.getByText("coach@procoach.app")).toBeInTheDocument();
    expect(screen.getByText("Atletas ativos")).toBeInTheDocument();
    expect(screen.getByText("Lucas Silva")).toBeInTheDocument();
    expect(screen.getByText("Mariana Costa")).toBeInTheDocument();
    expect(screen.getByText("Rafael Mendes")).toBeInTheDocument();
    expect(screen.getByText("Hipertrofia")).toBeInTheDocument();
    expect(screen.getByText("Cutting")).toBeInTheDocument();
    expect(screen.getByText("Recomposição")).toBeInTheDocument();

    expect(
      screen.queryByRole("link", { name: /dieta|treino|avaliação/i })
    ).not.toBeInTheDocument();
  });

  it("requires a reason and suspends an active coach", async () => {
    const user = userEvent.setup();
    renderDetail(MOCK_COACH_CREDENTIALS.id);

    await screen.findByRole("heading", { name: "Vinícius Coach" });
    await user.click(screen.getByRole("button", { name: "Suspender" }));

    expect(
      screen.getByRole("heading", { name: "Suspender coach" })
    ).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Suspender coach" }));
    expect(
      await screen.findByText("Informe o motivo da alteração de status")
    ).toBeInTheDocument();

    await user.type(screen.getByLabelText("Motivo"), "Inadimplência recorrente");
    await user.click(screen.getByRole("button", { name: "Suspender coach" }));

    expect(
      await screen.findByText(/Vinícius Coach foi suspenso/i)
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText("Suspenso")).toBeInTheDocument();
    });
  });

  it("reactivates a suspended coach and displays their isolated athlete roster", async () => {
    const user = userEvent.setup();
    renderDetail(SUSPENDED_COACH_ID);

    const heading = await screen.findByRole("heading", {
      name: "Bruno Henrique Cavalcanti",
    });
    expect(screen.getByText("Camila Andrade")).toBeInTheDocument();
    expect(screen.getByText("Diego Ferreira")).toBeInTheDocument();
    expect(screen.queryByText("Lucas Silva")).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Reativar" }));
    await user.type(screen.getByLabelText("Motivo"), "Situação regularizada");
    await user.click(screen.getByRole("button", { name: "Reativar coach" }));

    expect(
      await screen.findByText(/Bruno Henrique Cavalcanti foi reativado/i)
    ).toBeInTheDocument();
    const header = heading.closest("header")!;
    await waitFor(() => {
      expect(header).toHaveTextContent("Ativo");
    });
  });

  it("blocks archiving with active athletes and shows the count", async () => {
    const user = userEvent.setup();
    renderDetail(MOCK_COACH_CREDENTIALS.id);

    await screen.findByRole("heading", { name: "Vinícius Coach" });
    await user.click(screen.getByRole("button", { name: "Arquivar" }));
    await user.type(screen.getByLabelText("Motivo"), "Encerramento de contrato");
    await user.click(screen.getByRole("button", { name: "Arquivar coach" }));

    expect(
      await screen.findByText(/há 2 atleta\(s\) ativo\(s\) na carteira/i)
    ).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Vinícius Coach" })
    ).toBeInTheDocument();
  });

  it("resends and revokes a pending invite", async () => {
    const user = userEvent.setup();
    renderDetail(PENDING_INVITE_COACH_ID);

    await screen.findByRole("heading", {
      name: "Maria Fernanda de Albuquerque Vasconcelos",
    });
    expect(screen.getByText("Nenhum atleta na carteira")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Reenviar convite" }));
    await user.click(screen.getByRole("button", { name: "Confirmar reenvio" }));

    expect(await screen.findByText("Copie este link agora")).toBeInTheDocument();
    const link = screen.getByLabelText("Novo link de convite") as HTMLInputElement;
    expect(link.value).toContain("/convite-coach/tok_");
    await user.click(screen.getByRole("button", { name: "Fechar" }));

    await user.click(screen.getByRole("button", { name: "Revogar convite" }));
    await user.click(screen.getByRole("button", { name: "Confirmar revogação" }));

    expect(
      await screen.findByText(/Convite revogado/i)
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText("Desabilitado")).toBeInTheDocument();
    });
  });

  it("shows a clear not-found state for archived coaches", async () => {
    renderDetail(ARCHIVED_COACH_ID);

    expect(
      await screen.findByText("Coach não encontrado ou arquivado")
    ).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "Voltar para coaches" })
    ).toHaveAttribute("href", "/admin/coaches");
  });
});
