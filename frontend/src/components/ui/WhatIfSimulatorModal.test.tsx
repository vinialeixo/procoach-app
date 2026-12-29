import { fireEvent, render, screen, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { WhatIfSimulatorModal } from "./WhatIfSimulatorModal";

const baseline = {
  weightKg: 80,
  tmbKcal: 1800,
  neatKcal: 700,
  tefKcal: 250,
  trainingKcal: 250,
  getKcal: 3000,
};

const currentDiet = { calories: 2800, protein: 160, carbohydrates: 340, fat: 64 };

function renderModal(overrides: Partial<Parameters<typeof WhatIfSimulatorModal>[0]> = {}) {
  const onUse = vi.fn();
  const onClose = vi.fn();
  render(
    <WhatIfSimulatorModal
      open
      onClose={onClose}
      baseline={baseline}
      currentDiet={currentDiet}
      currentBalanceKcal={-200}
      weightKg={80}
      onUse={onUse}
      {...overrides}
    />
  );
  return { onUse, onClose };
}

describe("WhatIfSimulatorModal (#315)", () => {
  it("abre ancorado na dieta atual e avisa que a simulação é efêmera", () => {
    renderModal();
    expect(screen.getByRole("dialog", { name: /Simular ajuste \(What-If\)/i })).toBeInTheDocument();
    expect(screen.getByRole("note")).toHaveTextContent(/Nada é salvo/i);
    const table = screen.getByRole("table");
    const caloriesRow = within(table).getByRole("row", { name: /Calorias/ });
    expect(caloriesRow).toHaveTextContent("2.800 kcal");
  });

  it("aplica o preset de déficit e mostra os novos números ao vivo", () => {
    renderModal();
    fireEvent.click(screen.getByRole("button", { name: /Recompor déficit −20% GET/i }));
    const table = screen.getByRole("table");
    expect(within(table).getByRole("row", { name: /Calorias/ })).toHaveTextContent("2.400 kcal");
    expect(screen.getByRole("button", { name: /Recompor déficit/i })).toHaveAttribute(
      "aria-pressed",
      "true"
    );
  });

  it("avisa quando proteína + gordura excedem as calorias e trava carboidrato em zero", () => {
    renderModal();
    fireEvent.click(screen.getByRole("button", { name: "Calorias fixas" }));
    fireEvent.change(screen.getByLabelText("Calorias-alvo (kcal)"), {
      target: { value: "1200" },
    });
    fireEvent.change(screen.getByLabelText("Proteína (g/kg)"), { target: { value: "3" } });
    fireEvent.change(screen.getByLabelText("Gordura (g/kg)"), { target: { value: "1.5" } });
    const list = screen.getByRole("list", { name: /Avisos nutricionais/i });
    expect(list).toBeInTheDocument();
    expect(
      within(screen.getByRole("table")).getByRole("row", { name: /Carboidrato/ })
    ).toHaveTextContent("0 g");
  });

  it("entrega o cenário com motivo editável ao clicar em usar na nova versão", () => {
    const { onUse } = renderModal();
    fireEvent.click(screen.getByRole("button", { name: /Recompor déficit −20% GET/i }));
    fireEvent.click(screen.getByRole("button", { name: "Usar na nova versão de Dieta" }));
    expect(onUse).toHaveBeenCalledTimes(1);
    const prefill = onUse.mock.calls[0][0];
    expect(prefill).toMatchObject({
      objective: "CUTTING",
      calories: 2400,
      protein: 160,
      fat: 64,
    });
    expect(prefill.changeReason).toContain("What-If");
  });

  it("sem dieta atual indica v1 e esconde deltas", () => {
    renderModal({ currentDiet: null, currentBalanceKcal: null });
    expect(screen.getByText(/ainda não tem dieta/i)).toBeInTheDocument();
  });
});
