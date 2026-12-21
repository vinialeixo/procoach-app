import type { ReactNode } from "react";
import { describe, it, expect, vi, beforeEach } from "vitest";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { apiClient } from "@/lib/api-client";
import { ForgotPasswordPage } from "./ForgotPasswordPage";
import { ResetPasswordPage } from "./ResetPasswordPage";
import { AccountChangePasswordPage } from "./AccountChangePasswordPage";

function renderWithProviders(ui: ReactNode, initialEntries = ["/"]) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={initialEntries}>{ui}</MemoryRouter>
    </QueryClientProvider>
  );
}

describe("Password reset and change password flow (Issue #146)", () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it("validates email and submits forgot-password request", async () => {
    const postSpy = vi.spyOn(apiClient, "post").mockResolvedValueOnce({
      data: {
        message:
          "Se o e-mail estiver cadastrado, enviaremos instruções para redefinir sua senha.",
      },
    });
    const user = userEvent.setup();

    renderWithProviders(<ForgotPasswordPage />, ["/esqueci-senha"]);

    await user.click(
      screen.getByRole("button", { name: /enviar link de recuperação/i })
    );
    expect(await screen.findByText(/informe seu e-mail/i)).toBeInTheDocument();

    await user.type(screen.getByLabelText(/e-mail/i), "coach@procoach.local");
    await user.click(
      screen.getByRole("button", { name: /enviar link de recuperação/i })
    );

    await waitFor(() => {
      expect(postSpy).toHaveBeenCalledWith("/auth/forgot-password", {
        email: "coach@procoach.local",
      });
    });
    expect(await screen.findByText(/solicitação enviada/i)).toBeInTheDocument();
  });

  it("resets password using token from query string and validates confirmation", async () => {
    const postSpy = vi
      .spyOn(apiClient, "post")
      .mockResolvedValueOnce({ data: undefined });
    const user = userEvent.setup();

    renderWithProviders(
      <Routes>
        <Route path="/redefinir-senha" element={<ResetPasswordPage />} />
      </Routes>,
      ["/redefinir-senha?token=abc123token"]
    );

    await user.type(screen.getByLabelText(/^nova senha$/i), "NovaSenha123");
    await user.type(screen.getByLabelText(/confirmar nova senha/i), "Diferente123");
    await user.click(screen.getByRole("button", { name: /salvar nova senha/i }));

    expect(await screen.findByText(/as senhas não conferem/i)).toBeInTheDocument();
    expect(postSpy).not.toHaveBeenCalled();

    await user.clear(screen.getByLabelText(/confirmar nova senha/i));
    await user.type(screen.getByLabelText(/confirmar nova senha/i), "NovaSenha123");
    await user.click(screen.getByRole("button", { name: /salvar nova senha/i }));

    await waitFor(() => {
      expect(postSpy).toHaveBeenCalledWith("/auth/reset-password", {
        token: "abc123token",
        newPassword: "NovaSenha123",
      });
    });
    expect(await screen.findByText(/senha redefinida/i)).toBeInTheDocument();
  });

  it("changes password for authenticated user via /auth/change-password", async () => {
    const postSpy = vi
      .spyOn(apiClient, "post")
      .mockResolvedValueOnce({ data: undefined });
    const user = userEvent.setup();

    renderWithProviders(<AccountChangePasswordPage />, ["/alterar-senha"]);

    await user.type(screen.getByLabelText(/senha atual/i), "SenhaAtual123");
    await user.type(screen.getByLabelText(/^nova senha$/i), "NovaSenhaForte456");
    await user.type(
      screen.getByLabelText(/confirmar nova senha/i),
      "NovaSenhaForte456"
    );
    await user.click(screen.getByRole("button", { name: /salvar nova senha/i }));

    await waitFor(() => {
      expect(postSpy).toHaveBeenCalledWith("/auth/change-password", {
        currentPassword: "SenhaAtual123",
        newPassword: "NovaSenhaForte456",
      });
    });
    expect(await screen.findByText(/senha atualizada/i)).toBeInTheDocument();
  });
});
