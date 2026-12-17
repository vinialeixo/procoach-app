import { ReactNode } from "react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { apiClient } from "@/lib/api-client";
import { AssessmentCreatePage } from "./AssessmentCreatePage";

vi.mock("@/lib/api-client", () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

vi.mock("@/layouts/AppShell", () => ({
  AppShell: ({ children }: { children: ReactNode }) => <div>{children}</div>,
}));

function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={["/coach/athletes/ath-1/assessments/new"]}>
        <Routes>
          <Route
            path="/coach/athletes/:id/assessments/new"
            element={<AssessmentCreatePage />}
          />
          <Route path="/coach/athletes/:id" element={<div>Ficha do atleta</div>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe("AssessmentCreatePage (T-118 / #260)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(apiClient.get).mockImplementation(async (url: string) => {
      if (url === "/athletes/ath-1") {
        return {
          data: {
            id: "ath-1",
            name: "Lucas Silva",
            sex: "MALE",
            birthDate: "1995-05-10",
            height: 180,
            weight: 80,
            goal: "HYPERTROPHY",
            status: "ACTIVE",
            createdAt: "2026-11-10T00:00:00Z",
          },
        };
      }
      if (url === "/assessments") {
        return { data: [] };
      }
      return { data: [] };
    });
  });

  it("permite escolher equação de TMB e fator de atividade com prévia ao vivo do GCDT", async () => {
    const user = userEvent.setup();
    vi.mocked(apiClient.post).mockResolvedValueOnce({
      data: {
        id: "assess-1",
        athleteId: "ath-1",
        assessmentDate: "2026-12-16",
        weightKg: 80,
        heightCm: 180,
        bodyFatPercentage: null,
        muscleMassKg: null,
        waistCm: null,
        hipCm: null,
        bmrEquation: "MIFFLIN_ST_JEOR",
        activityFactor: 1.55,
        createdAt: "2026-12-16T10:00:00Z",
        metrics: {
          imc: 24.7,
          tmbKcal: 1770,
          getKcal: 2744,
          weightChangeKg: null,
          weightChangePercent: null,
        },
      },
    });

    renderPage();

    await waitFor(() => {
      expect(screen.getByLabelText("Peso (kg)")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Peso (kg)"), "80");
    await user.selectOptions(screen.getByLabelText("Equação de TMB"), "MIFFLIN_ST_JEOR");
    await user.click(screen.getByRole("button", { name: "Moderado (1,55)" }));

    expect(screen.getByText("Prévia de cálculos metabólicos")).toBeInTheDocument();
    expect(screen.getByLabelText("Fator de atividade (NEAT)")).toHaveValue(1.55);

    await user.click(screen.getByRole("button", { name: "Registrar avaliação" }));

    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith(
        "/assessments",
        expect.objectContaining({
          athleteId: "ath-1",
          weightKg: 80,
          heightCm: 180,
          bmrEquation: "MIFFLIN_ST_JEOR",
          activityFactor: 1.55,
        })
      );
    });
  });

  it("exibe aviso quando Katch-McArdle é selecionada sem % de gordura", async () => {
    const user = userEvent.setup();
    renderPage();

    await waitFor(() => {
      expect(screen.getByLabelText("Equação de TMB")).toBeInTheDocument();
    });

    await user.selectOptions(screen.getByLabelText("Equação de TMB"), "KATCH_MCARDLE");

    expect(
      screen.getByText(/Katch-McArdle requer % de gordura corporal/i)
    ).toBeInTheDocument();
  });
});
