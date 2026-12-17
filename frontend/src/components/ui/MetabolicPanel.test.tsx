import { MemoryRouter } from "react-router-dom";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { MetabolicPanel } from "./MetabolicPanel";

describe("MetabolicPanel (T-118 / #260)", () => {
  it("exibe KPIs compactos e expande decomposição TMB + NEAT + TEF + Treino = GET", async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter>
        <MetabolicPanel
          weightKg={80}
          heightCm={180}
          imc={24.7}
          tmbKcal={1800}
          bmrEquation="MIFFLIN_ST_JEOR"
          activityFactor={1.55}
          neatKcal={990}
          tefKcal={0}
          trainingKcal={220}
          getKcal={3010}
          assessmentDate="2026-12-01"
          classification="DEFICIT"
          balanceKcal={-510}
        />
      </MemoryRouter>
    );

    expect(screen.getByText(/Mifflin-St Jeor/)).toBeInTheDocument();
    expect(screen.getByText("Déficit")).toBeInTheDocument();
    expect(screen.getByText(/3\.010 kcal\/dia/)).toBeInTheDocument();
    expect(screen.queryByText(/Baseado na avaliação/)).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Ver decomposição do GCDT" }));

    expect(screen.getByText(/Baseado na avaliação de 01\/12\/2026/)).toBeInTheDocument();
    expect(screen.getByText(/inclui gasto médio diário de treino/)).toBeInTheDocument();
  });

  it("exibe estado vazio com CTA para registrar avaliação quando sem GET", () => {
    render(
      <MemoryRouter>
        <MetabolicPanel missingAssessmentHref="/coach/athletes/ath-1/assessments/new" />
      </MemoryRouter>
    );

    expect(screen.getByText("Cálculos metabólicos indisponíveis")).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "Registrar avaliação" })
    ).toHaveAttribute("href", "/coach/athletes/ath-1/assessments/new");
  });

  it("exibe erro com botão Tentar novamente", async () => {
    const user = userEvent.setup();
    const onRetry = vi.fn();
    render(
      <MemoryRouter>
        <MetabolicPanel isError onRetry={onRetry} />
      </MemoryRouter>
    );

    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });
});
