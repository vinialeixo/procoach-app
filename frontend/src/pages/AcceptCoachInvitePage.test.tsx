import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi, beforeEach } from "vitest";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { AcceptCoachInvitePage } from "./AcceptCoachInvitePage";
import { apiClient } from "@/lib/api-client";

vi.mock("@/lib/api-client", () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

function renderPage(token = "tok-123") {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/convite-coach/${token}`]}>
        <Routes>
          <Route path="/convite-coach/:token" element={<AcceptCoachInvitePage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe("AcceptCoachInvitePage", () => {
  it("exibe Convite inválido e link Entrar para /login quando o convite falha", async () => {
    vi.mocked(apiClient.get).mockRejectedValueOnce(new Error("Not found"));
    renderPage();

    expect(await screen.findByText("Convite inválido")).toBeInTheDocument();
    const link = screen.getByRole("link", { name: "Entrar" });
    expect(link).toHaveAttribute("href", "/login");
    expect(link.closest("p")).toHaveClass("login-page__register-link");
  });

  it("renderiza campos com largura total quando o convite é válido", async () => {
    vi.mocked(apiClient.get).mockResolvedValueOnce({
      data: {
        coachName: "Coach Silva",
        email: "silva@procoach.app",
        expiresAt: "2026-12-31T23:59:59Z",
      },
    });
    renderPage();

    expect(await screen.findByText("Olá, Coach Silva")).toBeInTheDocument();
    expect(screen.getByLabelText("E-mail do convite")).toHaveClass("pc-field__input");
    expect(screen.getByLabelText("Senha")).toHaveClass("pc-field__input");
    expect(screen.getByLabelText("Repita a senha")).toHaveClass("pc-field__input");
  });
});
