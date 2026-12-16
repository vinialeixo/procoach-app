import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi, beforeEach } from "vitest";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { AthleteListPage } from "./AthleteListPage";
import { AthleteDetailPage } from "./AthleteDetailPage";
import { apiClient } from "@/lib/api-client";
import { rememberInviteLink } from "@/lib/invites";

vi.mock("@/lib/api-client", () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

function createClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
}

beforeEach(() => {
  vi.clearAllMocks();
  sessionStorage.clear();
});

describe("Athlete Access & Invites (Issue #98 / T-082)", () => {
  it("displays access badges in AthleteListPage for each athlete access state", async () => {
    vi.mocked(apiClient.get).mockResolvedValueOnce({
      data: [
        {
          id: "ath-1",
          name: "Atleta com Acesso",
          sex: "MALE",
          birthDate: "1995-05-10",
          height: 175,
          weight: 75,
          goal: "HYPERTROPHY",
          status: "ACTIVE",
          createdAt: "2026-11-10T10:00:00Z",
          hasCredential: true,
          pendingInvite: null,
        },
        {
          id: "ath-2",
          name: "Atleta com Convite",
          sex: "FEMALE",
          birthDate: "1998-08-20",
          height: 165,
          weight: 60,
          goal: "CUTTING",
          status: "ACTIVE",
          createdAt: "2026-11-10T11:00:00Z",
          hasCredential: false,
          pendingInvite: {
            id: "inv-2",
            email: "convite@atleta.com",
            expiresAt: "2026-11-19T10:00:00Z",
          },
        },
        {
          id: "ath-3",
          name: "Atleta sem Acesso",
          sex: "MALE",
          birthDate: "2000-01-01",
          height: 180,
          weight: 85,
          goal: "BULKING",
          status: "ACTIVE",
          createdAt: "2026-11-10T12:00:00Z",
          hasCredential: false,
          pendingInvite: null,
        },
      ],
    });

    render(
      <QueryClientProvider client={createClient()}>
        <MemoryRouter initialEntries={["/coach/athletes"]}>
          <Routes>
            <Route path="/coach/athletes" element={<AthleteListPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText("Atleta com Acesso")).toBeInTheDocument();
      expect(screen.getByText("Atleta com Convite")).toBeInTheDocument();
      expect(screen.getByText("Atleta sem Acesso")).toBeInTheDocument();
    });

    // Coluna Acesso e seus badges
    expect(screen.getByText("Tem acesso")).toBeInTheDocument();
    const pendingBadge = screen.getByText("Convite pendente");
    expect(pendingBadge).toBeInTheDocument();
    expect(pendingBadge).toHaveAttribute(
      "title",
      expect.stringMatching(/convite@atleta\.com.*expira em/i)
    );
    expect(screen.getByText("Sem acesso")).toBeInTheDocument();

    // Ações acessíveis diretamente na listagem
    expect(screen.getByRole("button", { name: "Convidar" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Gerenciar convite" })).toBeInTheDocument();
  });

  it("displays access status and pending invite section on AthleteDetailPage", async () => {
    const user = userEvent.setup();
    const confirmSpy = vi.spyOn(window, "confirm");

    // Mock athlete query
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === "/athletes/ath-pending") {
        return Promise.resolve({
          data: {
            id: "ath-pending",
            name: "Lucas Pereira",
            email: "lucas@exemplo.com",
            sex: "MALE",
            birthDate: "1992-04-12",
            height: 178,
            weight: 76,
            goal: "MAINTENANCE",
            status: "ACTIVE",
            createdAt: "2026-11-10T00:00:00Z",
            hasCredential: false,
            pendingInvite: {
              id: "inv-pending-1",
              email: "lucas@exemplo.com",
              expiresAt: "2026-11-18T10:00:00Z",
            },
          },
        });
      }
      if (url === "/athletes/ath-pending/invites") {
        return Promise.resolve({
          data: [
            {
              id: "inv-pending-1",
              athleteId: "ath-pending",
              email: "lucas@exemplo.com",
              expiresAt: "2026-11-18T10:00:00Z",
              createdAt: "2026-11-11T10:00:00Z",
              status: "PENDING",
            },
          ],
        });
      }
      if (url.includes("/assessments")) {
        return Promise.resolve({ data: [] });
      }
      if (url.includes("/diets")) {
        return Promise.resolve({ data: [] });
      }
      return Promise.reject(new Error(`Not found: ${url}`));
    });

    vi.mocked(apiClient.post).mockResolvedValue({
      data: {
        id: "inv-pending-1",
        athleteId: "ath-pending",
        email: "lucas@exemplo.com",
        expiresAt: "2026-11-18T10:00:00Z",
        createdAt: "2026-11-11T10:00:00Z",
        status: "REVOKED",
      },
    });

    // O link de convite só existe no momento da criação (o token nunca volta
    // na listagem do T-077): simula o cache do POST /auth/invites.
    rememberInviteLink("ath-pending", "/convite/tok-123");

    // jsdom não implementa navigator.clipboard (getter sem setter).
    Object.defineProperty(navigator, "clipboard", {
      configurable: true,
      value: { writeText: vi.fn().mockResolvedValue(undefined) },
    });

    render(
      <QueryClientProvider client={createClient()}>
        <MemoryRouter initialEntries={["/coach/athletes/ath-pending"]}>
          <Routes>
            <Route path="/coach/athletes/:id" element={<AthleteDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    // Header badge
    await waitFor(() => {
      expect(screen.getByText("Lucas Pereira")).toBeInTheDocument();
      expect(screen.getAllByText("Convite pendente").length).toBeGreaterThan(0);
    });

    // Seção de convites
    expect(screen.getByRole("heading", { name: "Acesso ao aplicativo" })).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText(/Convite pendente: lucas@exemplo.com/)).toBeInTheDocument();
    });

    // Copiar link
    const copyButton = screen.getByRole("button", { name: "Copiar link" });
    await user.click(copyButton);
    await waitFor(() => {
      expect(screen.getByRole("button", { name: "Link copiado!" })).toBeInTheDocument();
    });

    // Revogar convite via Modal acessível (#208)
    try {
      const revokeButton = screen.getByRole("button", { name: "Revogar convite" });
      await user.click(revokeButton);

      const dialog = screen.getByRole("dialog", { name: "Revogar convite" });
      await user.click(within(dialog).getByRole("button", { name: "Revogar convite" }));

      await waitFor(() => {
        expect(confirmSpy).not.toHaveBeenCalled();
        expect(apiClient.post).toHaveBeenCalledWith(
          "/athletes/ath-pending/invites/inv-pending-1/revoke"
        );
      });
    } finally {
      confirmSpy.mockRestore();
    }
  });

  it("disables 'Convidar para o app' button when athlete hasCredential is true", async () => {
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === "/athletes/ath-has-access") {
        return Promise.resolve({
          data: {
            id: "ath-has-access",
            name: "Marina Costa",
            sex: "FEMALE",
            birthDate: "1994-06-15",
            height: 168,
            weight: 62,
            goal: "HYPERTROPHY",
            status: "ACTIVE",
            createdAt: "2026-11-10T00:00:00Z",
            hasCredential: true,
            pendingInvite: null,
          },
        });
      }
      if (url === "/athletes/ath-has-access/invites") {
        return Promise.resolve({ data: [] });
      }
      return Promise.resolve({ data: [] });
    });

    render(
      <QueryClientProvider client={createClient()}>
        <MemoryRouter initialEntries={["/coach/athletes/ath-has-access"]}>
          <Routes>
            <Route path="/coach/athletes/:id" element={<AthleteDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText("Marina Costa")).toBeInTheDocument();
      expect(screen.getAllByText("Tem acesso").length).toBeGreaterThan(0);
    });

    const inviteButton = screen.getByRole("button", { name: "Convidar para o app" });
    expect(inviteButton).toBeDisabled();
    expect(
      screen.getByText(/Atleta possui credencial ativa e acesso liberado ao aplicativo./)
    ).toBeInTheDocument();
  });
});

describe("T-098: UX do link de convite após recarregar (sem cache)", () => {
  it("shows guidance when pending invite exists but no cached link (page reload)", async () => {
    const user = userEvent.setup();

    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === "/athletes/ath-no-cache") {
        return Promise.resolve({
          data: {
            id: "ath-no-cache",
            name: "João Silva",
            email: "joao@exemplo.com",
            sex: "MALE",
            birthDate: "1990-01-01",
            height: 180,
            weight: 80,
            goal: "HYPERTROPHY",
            status: "ACTIVE",
            createdAt: "2026-11-10T00:00:00Z",
            hasCredential: false,
            pendingInvite: {
              id: "inv-no-cache",
              email: "joao@exemplo.com",
              expiresAt: "2026-11-18T10:00:00Z",
            },
          },
        });
      }
      if (url === "/athletes/ath-no-cache/invites") {
        return Promise.resolve({
          data: [
            {
              id: "inv-no-cache",
              athleteId: "ath-no-cache",
              email: "joao@exemplo.com",
              expiresAt: "2026-11-18T10:00:00Z",
              createdAt: "2026-11-11T10:00:00Z",
              status: "PENDING",
            },
          ],
        });
      }
      if (url.includes("/assessments")) {
        return Promise.resolve({ data: [] });
      }
      if (url.includes("/diets")) {
        return Promise.resolve({ data: [] });
      }
      return Promise.reject(new Error(`Not found: ${url}`));
    });

    // NÃO chama rememberInviteLink — simula recarregar a página (sessionStorage limpo)

    render(
      <QueryClientProvider client={createClient()}>
        <MemoryRouter initialEntries={["/coach/athletes/ath-no-cache"]}>
          <Routes>
            <Route path="/coach/athletes/:id" element={<AthleteDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText("João Silva")).toBeInTheDocument();
    });

    // Deve exibir a orientação de que o link não está mais disponível
    await waitFor(() => {
      expect(screen.getByText(/Link do convite não disponível/)).toBeInTheDocument();
    });
    expect(screen.getByText(/O link de convite só é exibido uma vez/)).toBeInTheDocument();
    expect(screen.getByText(/Após recarregar a página ou trocar de sessão/)).toBeInTheDocument();
    expect(screen.getByText(/revogará automaticamente o convite pendente atual/)).toBeInTheDocument();

    // Botão "Copiar link" NÃO deve aparecer (sem cache)
    expect(screen.queryByRole("button", { name: "Copiar link" })).not.toBeInTheDocument();
    // Botão "Revogar convite" deve aparecer
    expect(screen.getByRole("button", { name: "Revogar convite" })).toBeInTheDocument();

    // Clicar em "Gerar novo convite" abre o modal de confirmação de reemissão
    const reissueButton = screen.getByRole("button", { name: "Gerar novo convite" });
    await user.click(reissueButton);

    // Deve mostrar o modal de confirmação (StateMessage kind="warning")
    await waitFor(() => {
      expect(screen.getByText(/Gerar novo convite\?/)).toBeInTheDocument();
    });
    expect(screen.getByText(/revogará o convite pendente atual/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Cancelar" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Sim, gerar novo convite" })).toBeInTheDocument();

    // Cancelar fecha o modal de confirmação
    await user.click(screen.getByRole("button", { name: "Cancelar" }));
    await waitFor(() => {
      expect(screen.queryByText(/Gerar novo convite\?/)).not.toBeInTheDocument();
    });
  });

  it("proceeds with reissue when confirmed (opens InviteAthleteModal)", async () => {
    const user = userEvent.setup();

    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === "/athletes/ath-reissue") {
        return Promise.resolve({
          data: {
            id: "ath-reissue",
            name: "Maria Santos",
            email: "maria@exemplo.com",
            sex: "FEMALE",
            birthDate: "1995-05-05",
            height: 165,
            weight: 58,
            goal: "CUTTING",
            status: "ACTIVE",
            createdAt: "2026-11-10T00:00:00Z",
            hasCredential: false,
            pendingInvite: {
              id: "inv-reissue",
              email: "maria@exemplo.com",
              expiresAt: "2026-11-18T10:00:00Z",
            },
          },
        });
      }
      if (url === "/athletes/ath-reissue/invites") {
        return Promise.resolve({
          data: [
            {
              id: "inv-reissue",
              athleteId: "ath-reissue",
              email: "maria@exemplo.com",
              expiresAt: "2026-11-18T10:00:00Z",
              createdAt: "2026-11-11T10:00:00Z",
              status: "PENDING",
            },
          ],
        });
      }
      if (url.includes("/assessments")) {
        return Promise.resolve({ data: [] });
      }
      if (url.includes("/diets")) {
        return Promise.resolve({ data: [] });
      }
      return Promise.reject(new Error(`Not found: ${url}`));
    });

    render(
      <QueryClientProvider client={createClient()}>
        <MemoryRouter initialEntries={["/coach/athletes/ath-reissue"]}>
          <Routes>
            <Route path="/coach/athletes/:id" element={<AthleteDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText("Maria Santos")).toBeInTheDocument();
    });

    // Exibe orientação
    await waitFor(() => {
      expect(screen.getByText(/Link do convite não disponível/)).toBeInTheDocument();
    });

    // Clica em "Gerar novo convite" -> abre confirmação
    await user.click(screen.getByRole("button", { name: "Gerar novo convite" }));
    await waitFor(() => {
      expect(screen.getByText(/Gerar novo convite\?/)).toBeInTheDocument();
    });

    // Confirma a reemissão
    await user.click(screen.getByRole("button", { name: "Sim, gerar novo convite" }));

    // Deve abrir o modal InviteAthleteModal
    await waitFor(() => {
      expect(screen.getByText(/Convidar Maria Santos para o app/)).toBeInTheDocument();
    });
    expect(screen.getByText(/O atleta usa este e-mail para entrar/)).toBeInTheDocument();
  });

  it("allows inviting an athlete directly from AthleteListPage without navigating", async () => {
    const user = userEvent.setup();

    vi.mocked(apiClient.get).mockResolvedValueOnce({
      data: [
        {
          id: "ath-no-acc",
          name: "Pedro Sem Acesso",
          email: "pedro@exemplo.com",
          sex: "MALE",
          birthDate: "1997-03-15",
          height: 180,
          weight: 80,
          goal: "HYPERTROPHY",
          status: "ACTIVE",
          createdAt: "2026-11-10T10:00:00Z",
          hasCredential: false,
          pendingInvite: null,
        },
      ],
    });

    render(
      <QueryClientProvider client={createClient()}>
        <MemoryRouter initialEntries={["/coach/athletes"]}>
          <Routes>
            <Route path="/coach/athletes" element={<AthleteListPage />} />
            <Route path="/coach/athletes/:id" element={<div>Detalhe</div>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText("Pedro Sem Acesso")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: "Convidar" }));

    expect(screen.queryByText("Detalhe")).not.toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText("Convidar Pedro Sem Acesso para o app")).toBeInTheDocument();
    });
    expect(screen.getByDisplayValue("pedro@exemplo.com")).toBeInTheDocument();
  });

  it("allows managing a pending invite directly from AthleteListPage", async () => {
    const user = userEvent.setup();

    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === "/athletes") {
        return Promise.resolve({
          data: [
            {
              id: "ath-pend-list",
              name: "Carla Pendente",
              sex: "FEMALE",
              birthDate: "1996-09-10",
              height: 164,
              weight: 59,
              goal: "MAINTENANCE",
              status: "ACTIVE",
              createdAt: "2026-11-10T10:00:00Z",
              hasCredential: false,
              pendingInvite: {
                id: "inv-list-1",
                email: "carla@exemplo.com",
                expiresAt: "2026-11-19T10:00:00Z",
              },
            },
          ],
        });
      }
      if (url === "/athletes/ath-pend-list/invites") {
        return Promise.resolve({
          data: [
            {
              id: "inv-list-1",
              athleteId: "ath-pend-list",
              email: "carla@exemplo.com",
              expiresAt: "2026-11-19T10:00:00Z",
              createdAt: "2026-11-12T10:00:00Z",
              status: "PENDING",
            },
          ],
        });
      }
      return Promise.resolve({ data: [] });
    });

    render(
      <QueryClientProvider client={createClient()}>
        <MemoryRouter initialEntries={["/coach/athletes"]}>
          <Routes>
            <Route path="/coach/athletes" element={<AthleteListPage />} />
            <Route path="/coach/athletes/:id" element={<div>Detalhe</div>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText("Carla Pendente")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: "Gerenciar convite" }));

    expect(screen.queryByText("Detalhe")).not.toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText("Convite de Carla Pendente")).toBeInTheDocument();
      expect(screen.getByText(/Convite pendente: carla@exemplo\.com/)).toBeInTheDocument();
    });
  });
});
