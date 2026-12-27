import { act, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { TourProvider, useTour } from "./TourProvider";
import { hasSeenTour } from "@/lib/tour/persistence";

function encodeFakeJwt(payload: Record<string, unknown>): string {
  const header = btoa(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const body = btoa(JSON.stringify(payload));
  return `${header}.${body}.sig`;
}

function Harness() {
  const { startTour } = useTour();
  return (
    <main>
      <h1>Painel do coach</h1>
      <section data-tour="coach-pulse">Pulso</section>
      <a href="/coach/athletes" data-tour="nav-coach-athletes">
        Atletas
      </a>
      <button
        type="button"
        data-tour="rail-tour-replay"
        onClick={() => startTour({ showWelcome: false })}
      >
        Rever tour
      </button>
    </main>
  );
}

function renderWithRoute(route: string) {
  return render(
    <MemoryRouter initialEntries={[route]}>
      <TourProvider>
        <Harness />
      </TourProvider>
    </MemoryRouter>
  );
}

describe("TourProvider (#341)", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    localStorage.clear();
    localStorage.setItem(
      "procoach.token",
      encodeFakeJwt({ sub: "coach-1", role: "COACH", exp: 9999999999 })
    );
    vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockReturnValue({
      top: 120,
      left: 160,
      width: 240,
      height: 64,
      right: 400,
      bottom: 184,
      x: 160,
      y: 120,
      toJSON: () => ({}),
    });
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it("abre boas-vindas no primeiro acesso e marca como visto ao clicar em Agora não", () => {
    renderWithRoute("/coach");
    act(() => {
      vi.advanceTimersByTime(600);
    });

    expect(
      screen.getByRole("dialog", { name: /Bem-vindo ao ProCoach/i })
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Agora não" }));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(hasSeenTour("coach-1")).toBe(true);
  });

  it("pula âncoras ausentes, recalcula progresso, navega por teclado e conclui", () => {
    renderWithRoute("/coach");
    act(() => {
      vi.advanceTimersByTime(600);
    });

    fireEvent.click(screen.getByRole("button", { name: "Começar tour" }));
    // Das 7 âncoras do Coach, apenas coach-pulse, nav-coach-athletes, coach-immutability (sem alvo) e rail-tour-replay existem no Harness
    expect(screen.getByText("Passo 1 de 4")).toBeInTheDocument();
    expect(screen.getByRole("dialog", { name: "Pulso da carteira" })).toBeInTheDocument();

    fireEvent.keyDown(document, { key: "ArrowRight" });
    expect(screen.getByText("Passo 2 de 4")).toBeInTheDocument();

    fireEvent.keyDown(document, { key: "ArrowLeft" });
    expect(screen.getByText("Passo 1 de 4")).toBeInTheDocument();

    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(hasSeenTour("coach-1")).toBe(true);
  });

  it("permite reabrir via botão Rever tour mesmo após visto", () => {
    renderWithRoute("/coach");
    const replayBtn = screen.getByRole("button", { name: "Rever tour" });
    fireEvent.click(replayBtn);

    expect(screen.getByRole("dialog", { name: "Pulso da carteira" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Pular tour" }));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("não dispara automaticamente em rotas não elegíveis", () => {
    renderWithRoute("/login");
    act(() => {
      vi.advanceTimersByTime(800);
    });
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });
});
