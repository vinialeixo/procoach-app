import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi, beforeEach } from "vitest";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { AthleteDetailPage } from "./AthleteDetailPage";
import { apiClient } from "@/lib/api-client";

vi.mock("@/lib/api-client", () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

const BASE_ATHLETE = {
  id: "ath-1",
  name: "Ana Souza",
  email: "ana@exemplo.com",
  sex: "FEMALE",
  birthDate: "1995-07-20",
  height: 165,
  weight: 60,
  goal: "HYPERTROPHY",
  status: "ACTIVE",
  createdAt: "2026-11-12T00:00:00Z",
  hasCredential: false,
  pendingInvite: null,
};

function setupGetMocks(athlete = BASE_ATHLETE) {
  vi.mocked(apiClient.get).mockImplementation(async (url: string) => {
    if (url === `/athletes/${athlete.id}`) {
      return { data: athlete };
    }
    return { data: [] };
  });
}

function renderDetail(athleteId = "ath-1") {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });

  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[`/coach/athletes/${athleteId}`]}>
        <Routes>
          <Route path="/coach/athletes/:id" element={<AthleteDetailPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe("AthleteDetailPage — edição cadastral (Issue #151)", () => {
  it("abre o modal de edição pré-preenchido e envia PATCH atualizando a ficha", async () => {
    const user = userEvent.setup();
    const updatedAthlete = {
      ...BASE_ATHLETE,
      name: "Ana Maria Souza",
      height: 168.5,
      weight: 61.5,
      goal: "CUTTING",
    };
    setupGetMocks(BASE_ATHLETE);
    vi.mocked(apiClient.patch).mockResolvedValueOnce({ data: updatedAthlete });

    renderDetail();

    expect(await screen.findByRole("heading", { name: "Ana Souza" })).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Editar dados" }));

    expect(screen.getByRole("dialog", { name: "Editar dados cadastrais" })).toBeInTheDocument();

    const nameInput = screen.getByLabelText(/^Nome/);
    const heightInput = screen.getByLabelText(/Altura \(cm\)/i);
    const weightInput = screen.getByLabelText(/Peso \(kg\)/i);
    const goalSelect = screen.getByLabelText(/Objetivo/i);

    await user.clear(nameInput);
    await user.type(nameInput, "Ana Maria Souza");
    await user.clear(heightInput);
    await user.type(heightInput, "168.5");
    await user.clear(weightInput);
    await user.type(weightInput, "61.5");
    await user.selectOptions(goalSelect, "CUTTING");

    setupGetMocks(updatedAthlete);
    await user.click(screen.getByRole("button", { name: "Salvar alterações" }));

    await waitFor(() => {
      expect(apiClient.patch).toHaveBeenCalledWith("/athletes/ath-1", {
        name: "Ana Maria Souza",
        email: "ana@exemplo.com",
        sex: "FEMALE",
        birthDate: "1995-07-20",
        height: 168.5,
        weight: 61.5,
        goal: "CUTTING",
      });
    });

    expect(await screen.findByRole("heading", { name: "Ana Maria Souza" })).toBeInTheDocument();
    expect(screen.getByText("Dados cadastrais atualizados com sucesso.")).toBeInTheDocument();
  });

  it("valida faixa de altura no formulário antes de enviar PATCH", async () => {
    const user = userEvent.setup();
    setupGetMocks();

    renderDetail();
    expect(await screen.findByRole("heading", { name: "Ana Souza" })).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Editar dados" }));

    const heightInput = screen.getByLabelText(/Altura \(cm\)/i);
    await user.clear(heightInput);
    await user.type(heightInput, "30");
    await user.click(screen.getByRole("button", { name: "Salvar alterações" }));

    expect(await screen.findByText(/Altura deve estar entre 50 e 300 cm/i)).toBeInTheDocument();
    expect(apiClient.patch).not.toHaveBeenCalled();
  });

  it("exibe erro no campo e-mail quando o backend retorna 409 EMAIL_ALREADY_REGISTERED", async () => {
    const user = userEvent.setup();
    setupGetMocks();
    vi.mocked(apiClient.patch).mockRejectedValueOnce({
      response: {
        status: 409,
        data: { code: "EMAIL_ALREADY_REGISTERED" },
      },
    });

    renderDetail();
    expect(await screen.findByRole("heading", { name: "Ana Souza" })).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Editar dados" }));
    const emailInput = screen.getByLabelText(/E-mail/i);
    await user.clear(emailInput);
    await user.type(emailInput, "outro@exemplo.com");
    await user.click(screen.getByRole("button", { name: "Salvar alterações" }));

    expect(
      await screen.findByText(/Este e-mail já pertence a um usuário cadastrado/i)
    ).toBeInTheDocument();
  });
});
