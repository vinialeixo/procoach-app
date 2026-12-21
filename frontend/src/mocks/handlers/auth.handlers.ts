import { http, HttpResponse } from "msw";
import {
  MOCK_ATHLETE_CREDENTIALS,
  findMockCoach,
  mockDb,
} from "../db";
import { createMockJwt, extractBearerPayload } from "../jwt";

type LoginBody = {
  email?: string;
  password?: string;
};

type RefreshBody = {
  refreshToken?: string;
};

type AcceptCoachInviteBody = {
  password?: string;
};

function makeRefreshToken(userId: string): string {
  return `mock-refresh:${userId}:${Date.now()}`;
}

function parseRefreshToken(token?: string): { userId: string; issuedAt: number } | null {
  if (!token) return null;
  if (token.startsWith("mock-refresh:")) {
    const parts = token.split(":");
    if (parts.length === 3) {
      const issuedAt = Number(parts[2]);
      if (Number.isFinite(issuedAt)) {
        return { userId: parts[1], issuedAt };
      }
    }
  }
  if (token.startsWith("mock-refresh-")) {
    return { userId: token.slice("mock-refresh-".length), issuedAt: Date.now() };
  }
  return null;
}

export const authHandlers = [
  http.post("/api/v1/auth/login", async ({ request }) => {
    const body = (await request.json()) as LoginBody;
    const identifier = body.email?.trim().toLowerCase() ?? "";
    const password = body.password ?? "";

    if (!identifier || !password || password === "wrong") {
      return HttpResponse.json(
        { code: "INVALID_CREDENTIALS", message: "E-mail ou senha incorretos." },
        { status: 401 }
      );
    }

    // 1) Administradores (aceita username ou e-mail — BR-ADM-10)
    const admin = mockDb.adminAccounts.find(
      (item) =>
        item.email.toLowerCase() === identifier ||
        item.username.toLowerCase() === identifier
    );
    if (admin) {
      if (!admin.enabled || password !== admin.password) {
        return HttpResponse.json(
          { code: "INVALID_CREDENTIALS", message: "E-mail ou senha incorretos." },
          { status: 401 }
        );
      }
      const accessToken = createMockJwt({
        sub: admin.id,
        role: "ADMIN",
        email: admin.email,
        name: admin.username,
        mustChangePassword: admin.mustChangePassword,
      });
      return HttpResponse.json({
        accessToken,
        refreshToken: makeRefreshToken(admin.id),
        tokenType: "Bearer",
        role: "ADMIN",
        mustChangePassword: admin.mustChangePassword,
      });
    }

    // 2) Atletas com credencial ativa
    const athlete = mockDb.athletes.find(
      (item) => item.email?.toLowerCase() === identifier && item.hasCredential
    );
    if (athlete) {
      const accessToken = createMockJwt({
        sub: athlete.id,
        role: "ATHLETE",
        athleteId: athlete.id,
        email: athlete.email ?? identifier,
        name: athlete.name,
      });
      return HttpResponse.json({
        accessToken,
        refreshToken: makeRefreshToken(athlete.id),
        tokenType: "Bearer",
        role: "ATHLETE",
        athleteId: athlete.id,
        mustChangePassword: false,
      });
    }

    // 3) Coaches cadastrados (bloqueia SUSPENDED, CANCELLED ou convite pendente — BR-ADM-03/05)
    const coach = mockDb.coaches.find(
      (item) => item.email.toLowerCase() === identifier
    );
    if (coach) {
      if (coach.status !== "ACTIVE" || coach.accessStatus !== "ACTIVE") {
        return HttpResponse.json(
          { code: "INVALID_CREDENTIALS", message: "E-mail ou senha incorretos." },
          { status: 401 }
        );
      }
      if (coach.password && password !== coach.password) {
        return HttpResponse.json(
          { code: "INVALID_CREDENTIALS", message: "E-mail ou senha incorretos." },
          { status: 401 }
        );
      }
      mockDb.currentCoachId = coach.id;
      const accessToken = createMockJwt({
        sub: coach.id,
        role: "COACH",
        email: coach.email,
        name: coach.name,
      });
      return HttpResponse.json({
        accessToken,
        refreshToken: makeRefreshToken(coach.id),
        tokenType: "Bearer",
        role: "COACH",
        mustChangePassword: false,
      });
    }

    return HttpResponse.json(
      { code: "INVALID_CREDENTIALS", message: "E-mail ou senha incorretos." },
      { status: 401 }
    );
  }),

  // Cadastro público de coach removido (BR-ADM-09 — convite-only)
  http.post("/api/v1/auth/register", () => {
    return HttpResponse.json(
      {
        code: "NOT_FOUND",
        message: "Cadastro público desativado. Novos coaches entram apenas por convite.",
      },
      { status: 404 }
    );
  }),

  http.post("/api/v1/auth/refresh", async ({ request }) => {
    let body: RefreshBody;
    try {
      body = (await request.json()) as RefreshBody;
    } catch {
      body = {};
    }

    const parsed = parseRefreshToken(body.refreshToken);
    if (parsed) {
      const admin = mockDb.adminAccounts.find((a) => a.id === parsed.userId);
      if (admin) {
        if (
          !admin.enabled ||
          (admin.passwordChangedAt !== null && parsed.issuedAt < admin.passwordChangedAt)
        ) {
          return HttpResponse.json(
            { code: "INVALID_REFRESH_TOKEN", message: "Sessão invalidada." },
            { status: 401 }
          );
        }
        const accessToken = createMockJwt({
          sub: admin.id,
          role: "ADMIN",
          email: admin.email,
          name: admin.username,
          mustChangePassword: admin.mustChangePassword,
        });
        return HttpResponse.json({
          accessToken,
          refreshToken: makeRefreshToken(admin.id),
          tokenType: "Bearer",
          role: "ADMIN",
          mustChangePassword: admin.mustChangePassword,
        });
      }

      const coach = mockDb.coaches.find((c) => c.id === parsed.userId);
      if (coach) {
        if (coach.status !== "ACTIVE" || coach.accessStatus !== "ACTIVE") {
          return HttpResponse.json(
            { code: "INVALID_REFRESH_TOKEN", message: "Sessão invalidada." },
            { status: 401 }
          );
        }
        const accessToken = createMockJwt({
          sub: coach.id,
          role: "COACH",
          email: coach.email,
          name: coach.name,
        });
        return HttpResponse.json({
          accessToken,
          refreshToken: makeRefreshToken(coach.id),
          tokenType: "Bearer",
          role: "COACH",
          mustChangePassword: false,
        });
      }

      const athlete = mockDb.athletes.find((a) => a.id === parsed.userId);
      if (athlete && athlete.hasCredential) {
        const accessToken = createMockJwt({
          sub: athlete.id,
          role: "ATHLETE",
          athleteId: athlete.id,
          email: athlete.email ?? MOCK_ATHLETE_CREDENTIALS.email,
          name: athlete.name,
        });
        return HttpResponse.json({
          accessToken,
          refreshToken: makeRefreshToken(athlete.id),
          tokenType: "Bearer",
          role: "ATHLETE",
          athleteId: athlete.id,
          mustChangePassword: false,
        });
      }
    }

    const activeCoach = findMockCoach(mockDb.currentCoachId);
    if (activeCoach.status !== "ACTIVE" || activeCoach.accessStatus !== "ACTIVE") {
      return HttpResponse.json(
        { code: "INVALID_REFRESH_TOKEN", message: "Sessão invalidada." },
        { status: 401 }
      );
    }
    const accessToken = createMockJwt({
      sub: activeCoach.id,
      role: "COACH",
      email: activeCoach.email,
      name: activeCoach.name,
    });
    return HttpResponse.json({
      accessToken,
      refreshToken: makeRefreshToken(activeCoach.id),
      tokenType: "Bearer",
      role: "COACH",
      mustChangePassword: false,
    });
  }),

  http.get("/api/v1/auth/me", ({ request }) => {
    const payload = extractBearerPayload(request);
    if (!payload || !payload.role) {
      return HttpResponse.json(
        { code: "UNAUTHORIZED", message: "Sessão inválida." },
        { status: 401 }
      );
    }

    if (payload.role === "ADMIN") {
      const admin = mockDb.adminAccounts.find((item) => item.id === payload.sub);
      return HttpResponse.json({
        id: payload.sub ?? admin?.id,
        role: "ADMIN",
        name: admin?.username ?? payload.name ?? "admin",
        email: admin?.email ?? payload.email ?? "admin@procoach.local",
        mustChangePassword: admin?.mustChangePassword ?? payload.mustChangePassword ?? false,
      });
    }

    if (payload.role === "ATHLETE") {
      const athlete =
        mockDb.athletes.find((item) => item.id === payload.athleteId) ??
        mockDb.athletes.find((item) => item.id === MOCK_ATHLETE_CREDENTIALS.athleteId);

      return HttpResponse.json({
        id: payload.sub ?? athlete?.id,
        role: "ATHLETE",
        athleteId: athlete?.id ?? payload.athleteId,
        name: athlete?.name ?? MOCK_ATHLETE_CREDENTIALS.name,
        email: athlete?.email ?? MOCK_ATHLETE_CREDENTIALS.email,
      });
    }

    const coach = findMockCoach(payload.sub ?? mockDb.currentCoachId);
    return HttpResponse.json({
      id: coach.id,
      role: "COACH",
      name: coach.name,
      email: coach.email,
    });
  }),

  http.get("/api/v1/auth/coach-invites/:token", ({ params }) => {
    const invite = mockDb.coachInvites.find(
      (item) => item.token === params.token
    );
    if (
      !invite ||
      invite.status !== "PENDING" ||
      new Date(invite.expiresAt).getTime() <= Date.now()
    ) {
      return HttpResponse.json(
        { code: "COACH_INVITE_NOT_FOUND", message: "Convite inválido ou expirado." },
        { status: 404 }
      );
    }
    return HttpResponse.json({
      coachName: invite.coachName,
      email: invite.email,
      expiresAt: invite.expiresAt,
    });
  }),

  http.post("/api/v1/auth/coach-invites/:token/accept", async ({ params, request }) => {
    const invite = mockDb.coachInvites.find(
      (item) => item.token === params.token
    );
    if (
      !invite ||
      invite.status !== "PENDING" ||
      new Date(invite.expiresAt).getTime() <= Date.now()
    ) {
      return HttpResponse.json(
        { code: "COACH_INVITE_NOT_FOUND", message: "Convite inválido ou expirado." },
        { status: 404 }
      );
    }

    const body = (await request.json()) as AcceptCoachInviteBody;
    const password = body.password ?? "";
    if (password.length < 8 || password.length > 72) {
      return HttpResponse.json(
        { code: "INVALID_PASSWORD", message: "Senha deve ter entre 8 e 72 caracteres" },
        { status: 400 }
      );
    }

    invite.status = "ACCEPTED";
    const coach = mockDb.coaches.find((item) => item.id === invite.coachId);
    if (coach) {
      coach.accessStatus = "ACTIVE";
      coach.inviteExpiresAt = null;
      coach.password = password;
      mockDb.currentCoachId = coach.id;
    }

    const accessToken = createMockJwt({
      sub: invite.coachId,
      role: "COACH",
      email: invite.email,
      name: invite.coachName,
    });
    return HttpResponse.json({
      accessToken,
      refreshToken: makeRefreshToken(invite.coachId),
      tokenType: "Bearer",
      role: "COACH",
      mustChangePassword: false,
    });
  }),

  // Issue #146: recuperação e troca de senha
  http.post("/api/v1/auth/forgot-password", () => {
    return HttpResponse.json(
      {
        message:
          "Se o e-mail estiver cadastrado, enviaremos instruções para redefinir sua senha.",
      },
      { status: 202 }
    );
  }),

  http.post("/api/v1/auth/reset-password", async ({ request }) => {
    const body = (await request.json()) as {
      token?: string;
      newPassword?: string;
    };
    if (!body.token || body.token === "invalid-token") {
      return HttpResponse.json(
        {
          code: "INVALID_PASSWORD_RESET_TOKEN",
          message: "Token de recuperação inválido ou expirado",
        },
        { status: 400 }
      );
    }
    const newPassword = body.newPassword ?? "";
    if (newPassword.length < 8 || newPassword.length > 72) {
      return HttpResponse.json(
        {
          code: "INVALID_PASSWORD",
          message: "A senha deve ter entre 8 e 72 caracteres",
        },
        { status: 400 }
      );
    }
    return new HttpResponse(null, { status: 204 });
  }),

  http.post("/api/v1/auth/change-password", async ({ request }) => {
    const payload = extractBearerPayload(request);
    if (!payload) {
      return HttpResponse.json(
        { code: "UNAUTHORIZED", message: "Sessão inválida." },
        { status: 401 }
      );
    }
    const body = (await request.json()) as {
      currentPassword?: string;
      newPassword?: string;
    };
    if (!body.currentPassword || body.currentPassword === "wrong") {
      return HttpResponse.json(
        { code: "INVALID_PASSWORD", message: "Senha atual incorreta" },
        { status: 400 }
      );
    }
    const newPassword = body.newPassword ?? "";
    if (newPassword.length < 8 || newPassword.length > 72) {
      return HttpResponse.json(
        {
          code: "INVALID_PASSWORD",
          message: "A senha deve ter entre 8 e 72 caracteres",
        },
        { status: 400 }
      );
    }
    return new HttpResponse(null, { status: 204 });
  }),
];
