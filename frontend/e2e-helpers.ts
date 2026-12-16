import { expect, type APIRequestContext } from "@playwright/test";

export const BACKEND_URL = "http://127.0.0.1:8080";
export const API_URL = `${BACKEND_URL}/api/v1`;

const DEFAULT_ADMIN_PASSWORD = "procoach";
const E2E_ADMIN_PASSWORD = "AdminForte2026!";

/**
 * Obtém um accessToken de administrador com `mustChangePassword = false`.
 *
 * Funciona tanto quando o spec roda sozinho (admin ainda com senha padrão
 * `procoach`, que é trocada para `AdminForte2026!`) quanto após
 * `admin-panel.spec.ts` já ter realizado a troca de senha na mesma instância H2.
 */
async function getAdminAccessToken(request: APIRequestContext): Promise<string> {
  const loginUpdated = await request.post(`${API_URL}/auth/login`, {
    data: { email: "admin", password: E2E_ADMIN_PASSWORD },
  });
  if (loginUpdated.ok()) {
    const body = (await loginUpdated.json()) as { accessToken: string };
    return body.accessToken;
  }

  const loginDefault = await request.post(`${API_URL}/auth/login`, {
    data: { email: "admin", password: DEFAULT_ADMIN_PASSWORD },
  });
  expect(loginDefault.status()).toBe(200);
  const defaultBody = (await loginDefault.json()) as { accessToken: string };

  const changePassword = await request.put(`${API_URL}/admin/me/password`, {
    headers: { Authorization: `Bearer ${defaultBody.accessToken}` },
    data: {
      currentPassword: DEFAULT_ADMIN_PASSWORD,
      newPassword: E2E_ADMIN_PASSWORD,
    },
  });
  expect(changePassword.status()).toBe(200);
  const updatedBody = (await changePassword.json()) as { accessToken?: string };
  if (updatedBody.accessToken) {
    return updatedBody.accessToken;
  }

  const relogin = await request.post(`${API_URL}/auth/login`, {
    data: { email: "admin", password: E2E_ADMIN_PASSWORD },
  });
  expect(relogin.status()).toBe(200);
  const reloginBody = (await relogin.json()) as { accessToken: string };
  return reloginBody.accessToken;
}

/**
 * Provisiona um coach pelo fluxo oficial convite-only (US-043):
 * admin cria o coach e emite convite -> coach aceita o convite e recebe sessão.
 */
export async function provisionCoach(
  request: APIRequestContext,
  options: { name?: string; email: string; password?: string }
): Promise<string> {
  const adminToken = await getAdminAccessToken(request);

  const createCoachResponse = await request.post(`${API_URL}/admin/coaches`, {
    headers: { Authorization: `Bearer ${adminToken}` },
    data: {
      name: options.name ?? "Coach de integração",
      email: options.email,
    },
  });
  expect(createCoachResponse.status()).toBe(201);
  const created = (await createCoachResponse.json()) as {
    invite: { token: string };
  };

  const acceptResponse = await request.post(
    `${API_URL}/auth/coach-invites/${created.invite.token}/accept`,
    {
      data: { password: options.password ?? "SenhaCoach123!" },
    }
  );
  expect(acceptResponse.status()).toBe(200);
  const session = (await acceptResponse.json()) as { accessToken: string };
  return session.accessToken;
}
