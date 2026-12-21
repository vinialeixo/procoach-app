import { afterEach, describe, expect, it, vi } from "vitest";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { createQueryClient } from "@/lib/query-client";
import { LandingPage } from "./LandingPage";
import { LoginPage } from "./LoginPage";
import { RoleRedirect } from "@/components/RoleRedirect";

function saveJwt(claims: Record<string, unknown>) {
  const payload = btoa(JSON.stringify(claims));
  localStorage.setItem("procoach.token", `header.${payload}.signature`);
}

function mockReducedMotion(matches: boolean) {
  Object.defineProperty(window, "matchMedia", {
    writable: true,
    configurable: true,
    value: vi.fn().mockImplementation((query: string) => ({
      matches: query === "(prefers-reduced-motion: reduce)" ? matches : false,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    })),
  });
}

function renderWithRouter(initialEntry = "/apresentacao") {
  const client = createQueryClient();
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <Routes>
          <Route path="/" element={<RoleRedirect />} />
          <Route path="/apresentacao" element={<LandingPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/coach" element={<div>Painel do Coach</div>} />
          <Route path="/athlete" element={<div>Painel do Atleta</div>} />
          <Route path="/admin" element={<div>Painel do Admin</div>} />
          <Route path="/admin/alterar-senha" element={<div>Alterar Senha</div>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

afterEach(() => {
  localStorage.clear();
  vi.restoreAllMocks();
});

describe("LandingPage", () => {
  it("renders all 5 editorial sections with real product mechanisms and no fabricated social proof", () => {
    mockReducedMotion(true);
    renderWithRouter("/apresentacao");

    // 1. Hero
    expect(
      screen.getByRole("heading", {
        level: 1,
        name: /Planilhas esquecem o que funcionou\. O ProCoach registra cada decisão\./i,
      })
    ).toBeInTheDocument();
    expect(screen.getByText("Rafael Oliveira Costa")).toBeInTheDocument();
    expect(screen.getByText("78,4 kg")).toBeInTheDocument();
    expect(screen.getByText("2.620 kcal")).toBeInTheDocument();
    expect(screen.getByText("-470 kcal")).toBeInTheDocument();

    // 2. Contraste Antes x Depois
    expect(
      screen.getByRole("heading", {
        level: 2,
        name: /Consultoria séria não cabe em/i,
      })
    ).toBeInTheDocument();
    expect(screen.getByText("Antes · Fluxo fragmentado")).toBeInTheDocument();
    expect(screen.getByText("Depois · ProCoach Ledger")).toBeInTheDocument();

    // 3. Versionamento Imutável
    expect(
      screen.getByRole("heading", {
        level: 2,
        name: /Nada é sobrescrito\. Cada ajuste vira evidência comparável\./i,
      })
    ).toBeInTheDocument();
    expect(screen.getByText(/v1 · Arquivada/i)).toBeInTheDocument();
    expect(screen.getByText(/v2 · Congelada/i)).toBeInTheDocument();
    expect(screen.getByText(/v3 · Aprovada & Vigente/i)).toBeInTheDocument();

    // 4. Switcher Coach / Atleta
    expect(
      screen.getByRole("heading", {
        level: 2,
        name: /Um workbench denso para você\. Um guia direto para o atleta\./i,
      })
    ).toBeInTheDocument();

    // 5. Princípios Editoriais & CTA Final
    expect(
      screen.getByRole("heading", {
        level: 2,
        name: /Por que coaches escolhem o ProCoach/i,
      })
    ).toBeInTheDocument();
    expect(screen.getByText("100% Coach-Led")).toBeInTheDocument();
    expect(screen.getByText("Carteira Isolada")).toBeInTheDocument();
    expect(screen.getByText("Rigor de Federação")).toBeInTheDocument();
    expect(
      screen.getByRole("heading", {
        level: 2,
        name: /Eleve o padrão técnico da sua consultoria\./i,
      })
    ).toBeInTheDocument();

    // Sem provas sociais ou preços fictícios
    expect(screen.queryByText(/R\$\s*\d+/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/depoimentos/i)).not.toBeInTheDocument();
  });

  it("switches between Coach and Athlete views via mouse click and keyboard arrows", async () => {
    mockReducedMotion(true);
    const user = userEvent.setup();
    renderWithRouter("/apresentacao");

    const tablist = screen.getByRole("tablist", {
      name: /Alternar visão da plataforma/i,
    });
    const coachTab = within(tablist).getByRole("tab", { name: "Visão do Coach" });
    const athleteTab = within(tablist).getByRole("tab", { name: "Visão do Atleta" });

    expect(coachTab).toHaveAttribute("aria-selected", "true");
    expect(athleteTab).toHaveAttribute("aria-selected", "false");
    expect(screen.getByText("Mesa de prescrição integrada")).toBeVisible();
    expect(screen.queryByText("Treino de hoje · Upper A")).not.toBeVisible();

    await user.click(athleteTab);
    expect(coachTab).toHaveAttribute("aria-selected", "false");
    expect(athleteTab).toHaveAttribute("aria-selected", "true");
    expect(screen.getByText("Treino de hoje · Upper A")).toBeVisible();
    expect(screen.queryByText("Mesa de prescrição integrada")).not.toBeVisible();

    // Keyboard navigation back to Coach tab
    athleteTab.focus();
    await user.keyboard("{ArrowLeft}");
    expect(coachTab).toHaveAttribute("aria-selected", "true");
    expect(coachTab).toHaveFocus();
    expect(screen.getByText("Mesa de prescrição integrada")).toBeVisible();
  });

  it("shows Entrar CTA when unauthenticated and Ir para o meu painel when authenticated", () => {
    mockReducedMotion(true);
    const { unmount } = renderWithRouter("/apresentacao");

    const header = screen.getByRole("banner");
    const loginLink = within(header).getByRole("link", { name: "Entrar" });
    expect(loginLink).toHaveAttribute("href", "/login");
    unmount();

    saveJwt({ role: "COACH", exp: Math.floor(Date.now() / 1000) + 300 });
    renderWithRouter("/apresentacao");
    const authHeader = screen.getByRole("banner");
    const dashboardLink = within(authHeader).getByRole("link", {
      name: "Ir para o meu painel",
    });
    expect(dashboardLink).toHaveAttribute("href", "/coach");
  });

  it("keeps RoleRedirect behavior intact for unauthenticated and authenticated users and exposes Conheça o ProCoach link on LoginPage", () => {
    mockReducedMotion(true);
    const { unmount } = renderWithRouter("/");

    expect(screen.getByRole("heading", { name: "Entrar" })).toBeInTheDocument();
    const knowMoreLink = screen.getByRole("link", { name: /Conheça o ProCoach/i });
    expect(knowMoreLink).toHaveAttribute("href", "/apresentacao");
    unmount();

    saveJwt({ role: "COACH", exp: Math.floor(Date.now() / 1000) + 300 });
    renderWithRouter("/");
    expect(screen.getByText("Painel do Coach")).toBeInTheDocument();
  });

  it("animates hero KPI metrics once when reduced motion is disabled and settles on final values without -0", async () => {
    mockReducedMotion(false);
    let now = 1000;
    vi.spyOn(performance, "now").mockImplementation(() => now);
    const callbacks: ((time: number) => void)[] = [];
    vi.spyOn(window, "requestAnimationFrame").mockImplementation((cb) => {
      callbacks.push(cb);
      return callbacks.length;
    });
    vi.spyOn(window, "cancelAnimationFrame").mockImplementation(() => {});

    renderWithRouter("/apresentacao");

    // Initial render starts at 0 without "-0 kcal"
    expect(screen.getByText("0,0 kg")).toBeInTheDocument();
    expect(screen.getAllByText("0 kcal")).toHaveLength(2);
    expect(screen.queryByText("-0 kcal")).not.toBeInTheDocument();

    // Advance past 700ms duration and flush final frame
    const { act } = await import("@testing-library/react");
    act(() => {
      now = 1750;
      const lastCb = callbacks.pop();
      lastCb?.(now);
    });

    expect(screen.getByText("78,4 kg")).toBeInTheDocument();
    expect(screen.getByText("2.620 kcal")).toBeInTheDocument();
    expect(screen.getByText("-470 kcal")).toBeInTheDocument();
  });
});
