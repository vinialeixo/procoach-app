import { http, HttpResponse } from "msw";
import {
  MOCK_ADMIN_CREDENTIALS,
  MOCK_ATHLETE_CREDENTIALS,
  MOCK_COACH_CREDENTIALS,
  mockDb,
  nextMockId,
} from "../db";
import { createMockJwt, extractBearerPayload } from "../jwt";

type LoginBody = {
  email?: string;
  password?: string;
};

type RegisterBody = {
  name?: string;
  email?: string;
  password?: string;
};

type AcceptCoachInviteBody = {
  password?: string;
};

export const authHandlers = [
  http.post("/api/v1/auth/login", async ({ request }) => {
    const body = (await request.json()) as LoginBody;
    const email = body.email?.trim().toLowerCase() ?? "";

    if (!email || !body.password || body.password === "wrong") {
      return HttpResponse.json(
        { code: "INVALID_CREDENTIALS", message: "E-mail ou senha incorretos." },
        { status: 401 }
      );
    }

    if (
      email === MOCK_ADMIN_CREDENTIALS.username ||
      email === MOCK_ADMIN_CREDENTIALS.email
    ) {
      const accessToken = createMockJwt({
        sub: MOCK_ADMIN_CREDENTIALS.id,
        role: "ADMIN",
        email: MOCK_ADMIN_CREDENTIALS.email,
        name: MOCK_ADMIN_CREDENTIALS.name,
        mustChangePassword: false,
      });
      return HttpResponse.json({
        accessToken,
        refreshToken: `mock-refresh-${MOCK_ADMIN_CREDENTIALS.id}`,
      });
    }

    const athlete = mockDb.athletes.find(
      (item) => item.email?.toLowerCase() === email && item.hasCredential
    );

    if (athlete) {
      const accessToken = createMockJwt({
        sub: athlete.id,
        role: "ATHLETE",
        athleteId: athlete.id,
        email: athlete.email ?? email,
        name: athlete.name,
      });
      return HttpResponse.json({
        accessToken,
        refreshToken: `mock-refresh-${athlete.id}`,
      });
    }

    const accessToken = createMockJwt({
      sub: mockDb.coach.id,
      role: "COACH",
      email: email || MOCK_COACH_CREDENTIALS.email,
      name: mockDb.coach.name,
    });

    return HttpResponse.json({
      accessToken,
      refreshToken: `mock-refresh-${mockDb.coach.id}`,
    });
  }),

  http.post("/api/v1/auth/register", async ({ request }) => {
    const body = (await request.json()) as RegisterBody;
    const email = body.email?.trim().toLowerCase() ?? "";
    const name = body.name?.trim() || "Novo Coach";

    if (!email || !body.password) {
      return HttpResponse.json(
        { code: "VALIDATION_ERROR", message: "Dados obrigatórios ausentes." },
        { status: 400 }
      );
    }

    const userId = nextMockId("coach");
    mockDb.coach = { id: userId, name, email };

    const accessToken = createMockJwt({
      sub: userId,
      role: "COACH",
      email,
      name,
    });

    return HttpResponse.json(
      {
        userId,
        accessToken,
        refreshToken: `mock-refresh-${userId}`,
      },
      { status: 201 }
    );
  }),

  http.post("/api/v1/auth/refresh", () => {
    const accessToken = createMockJwt({
      sub: mockDb.coach.id,
      role: "COACH",
      email: mockDb.coach.email,
      name: mockDb.coach.name,
    });
    return HttpResponse.json({
      accessToken,
      refreshToken: `mock-refresh-${mockDb.coach.id}`,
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

    return HttpResponse.json({
      id: payload.sub ?? mockDb.coach.id,
      role: "COACH",
      name: mockDb.coach.name,
      email: mockDb.coach.email,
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
    const coach = mockDb.adminCoaches.find(
      (item) => item.coachId === invite.coachId
    );
    if (coach) {
      coach.accessStatus = "ACTIVE";
      coach.inviteExpiresAt = null;
    }

    const accessToken = createMockJwt({
      sub: invite.coachId,
      role: "COACH",
      email: invite.email,
      name: invite.coachName,
    });
    return HttpResponse.json({
      accessToken,
      refreshToken: `mock-refresh-${invite.coachId}`,
      tokenType: "Bearer",
      role: "COACH",
      mustChangePassword: false,
    });
  }),
];
