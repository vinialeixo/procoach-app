import { useMutation, useQuery } from "@tanstack/react-query";
import { apiClient } from "./api-client";
import { saveSession } from "./auth";

/**
 * Convite do coach (primeira credencial) — contrato real do backend
 * (CoachInviteController, T-103/US-043):
 *
 *   GET  /auth/coach-invites/{token}         -> público: nome/e-mail/validade
 *   POST /auth/coach-invites/{token}/accept  -> público: define a senha e abre a sessão
 *
 * O link é de uso único, vale 7 dias e o token nunca é recuperável depois.
 * Convite inexistente, expirado, revogado ou já usado responde 404 genérico.
 */

export type CoachInvitePreview = {
  coachName: string;
  email: string;
  expiresAt: string;
};

async function getCoachInvitePreview(token: string): Promise<CoachInvitePreview> {
  const { data } = await apiClient.get<CoachInvitePreview>(
    `/auth/coach-invites/${token}`
  );
  return data;
}

async function acceptCoachInvite(token: string, password: string): Promise<void> {
  const { data } = await apiClient.post(`/auth/coach-invites/${token}/accept`, {
    password,
  });
  // O aceite já devolve a sessão autenticada do coach (auto-login).
  saveSession(data.accessToken, data.refreshToken);
}

// 404 é um estado esperado da tela ("convite inválido ou expirado"), não uma
// falha transitória: sem retry.
export function useCoachInvitePreview(token: string) {
  return useQuery({
    queryKey: ["coach-invites", token],
    queryFn: () => getCoachInvitePreview(token),
    enabled: Boolean(token),
    retry: false,
  });
}

export function useAcceptCoachInvite(token: string) {
  return useMutation({
    mutationFn: (password: string) => acceptCoachInvite(token, password),
  });
}
