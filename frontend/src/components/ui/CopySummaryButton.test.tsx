import { afterEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { CopySummaryButton } from "./CopySummaryButton";
import type { DietVersion } from "@/lib/diets";

const sampleDiet: DietVersion = {
  id: "diet-1",
  coachId: "coach-1",
  athleteId: "ath-1",
  objective: "CUTTING",
  macros: { calories: 2200, protein: 165, carbohydrates: 250, fat: 60 },
  meals: [],
  totals: { calories: 2200, protein: 165, carbohydrates: 250, fat: 60 },
  warnings: [],
  status: "APPROVED",
  version: 2,
  previousVersionId: null,
  changeReason: null,
  createdBy: "coach-1",
  updatedBy: "coach-1",
  createdAt: "2026-04-01T10:00:00Z",
  updatedAt: "2026-04-01T10:00:00Z",
  readOnly: false,
  deleted: false,
};

describe("CopySummaryButton", () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("copies in 1 click using clipboard API and announces via aria-live", async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, "clipboard", {
      value: { writeText },
      configurable: true,
    });

    render(
      <CopySummaryButton
        title="Nota de Entrega — Dieta v2"
        versionTag="v2"
        levels={[
          { value: "executive", label: "Executivo" },
          { value: "full", label: "Completo" },
        ]}
        getText={(level) => (level === "executive" ? "Resumo curto" : "Resumo completo")}
      />
    );

    fireEvent.click(screen.getByRole("button", { name: "Copiar resumo" }));

    await waitFor(() => {
      expect(writeText).toHaveBeenCalledWith("Resumo curto");
    });
    expect(await screen.findByText("Copiado!")).toBeInTheDocument();
    const live = document.querySelector('[aria-live="polite"]');
    expect(live?.textContent).toContain("Resumo copiado");
  });

  it("opens preview modal, switches detail levels, and shows card visual tab actions", () => {
    render(
      <CopySummaryButton
        title="Nota de Entrega — Dieta v2"
        versionTag="v1 → v2"
        levels={[
          { value: "executive", label: "Executivo" },
          { value: "full", label: "Completo" },
        ]}
        getText={(level) => (level === "executive" ? "Texto executivo" : "Texto completo")}
        getCardData={() => ({ kind: "diet", diet: sampleDiet, athleteName: "Ana" })}
      />
    );

    fireEvent.click(screen.getByRole("button", { name: /Visualizar/i }));
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(screen.getByText("v1 → v2")).toBeInTheDocument();
    expect(screen.getByDisplayValue("Texto executivo")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Completo" }));
    expect(screen.getByDisplayValue("Texto completo")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("tab", { name: /Card Visual/i }));
    expect(screen.getByRole("img", { name: /Prévia do card visual/i })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Copiar imagem/i })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Baixar PNG/i })).toBeInTheDocument();
  });

  it("falls back to manual selection modal when clipboard and execCommand fail", async () => {
    const writeText = vi.fn().mockRejectedValue(new Error("denied"));
    Object.defineProperty(navigator, "clipboard", {
      value: { writeText },
      configurable: true,
    });
    Object.defineProperty(document, "execCommand", {
      value: vi.fn().mockReturnValue(false),
      configurable: true,
    });

    render(
      <CopySummaryButton
        title="Nota de Entrega — Dieta v2"
        levels={[{ value: "executive", label: "Executivo" }]}
        getText={() => "Texto para seleção manual"}
      />
    );

    fireEvent.click(screen.getByRole("button", { name: "Copiar resumo" }));

    expect(await screen.findByRole("dialog")).toBeInTheDocument();
    expect(screen.getByText(/Não foi possível copiar automaticamente/i)).toBeInTheDocument();
    expect(screen.getByDisplayValue("Texto para seleção manual")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Selecionar texto" })).toBeInTheDocument();
  });
});
