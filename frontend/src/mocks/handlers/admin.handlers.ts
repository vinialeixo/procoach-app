import { http, HttpResponse } from "msw";
import {
  mockDb,
  nextMockId,
  MOCK_ADMIN_CREDENTIALS,
  MOCK_COACH_CREDENTIALS,
} from "../db";
import { createMockJwt, extractBearerPayload } from "../jwt";
import type {
  AdminAccount,
  AdminAthlete,
  AdminCoach,
  AdminCoachDetail,
  CoachAccessStatus,
  CoachStatus,
} from "@/lib/admin";

type CreateCoachBody = {
  name?: string;
  email?: string;
};

type ChangeStatusBody = {
  status?: CoachStatus;
  reason?: string;
};

type CreateAdminBody = {
  username?: string;
  email?: string;
  password?: string;
};

type PasswordBody = {
  currentPassword?: string;
  newPassword?: string;
};

function withoutPassword(account: AdminAccount): AdminAccount {
  return {
    id: account.id,
    username: account.username,
    email: account.email,
    enabled: account.enabled,
    mustChangePassword: account.mustChangePassword,
    createdAt: account.createdAt,
  };
}

function adminAthletesFor(coachId: string): AdminAthlete[] {
  // O mock ainda concentra a carteira operacional no coach principal.
  // Atletas de outros coaches entram na sincronização de mocks da T-111.
  if (coachId !== MOCK_COACH_CREDENTIALS.id) return [];

  return mockDb.athletes.map((athlete) => ({
    athleteId: athlete.id,
    name: athlete.name,
    status: athlete.status,
    goal: athlete.goal,
    accessStatus: athlete.hasCredential
      ? "HAS_ACCESS"
      : athlete.pendingInvite
        ? "INVITE_PENDING"
        : "NO_ACCESS",
    createdAt: athlete.createdAt,
  }));
}

function detailFor(coach: AdminCoach): AdminCoachDetail {
  const athletes = adminAthletesFor(coach.coachId);
  const hasMockRoster = athletes.length > 0;
  const activeAthleteCount = hasMockRoster
    ? athletes.filter((athlete) => athlete.status === "ACTIVE").length
    : coach.activeAthleteCount;
  const pausedAthleteCount = athletes.filter((athlete) => athlete.status === "PAUSED").length;
  const finishedAthleteCount = athletes.filter(
    (athlete) => athlete.status === "FINISHED"
  ).length;

  return {
    ...coach,
    athleteCount: hasMockRoster ? athletes.length : coach.athleteCount,
    activeAthleteCount,
    pausedAthleteCount: hasMockRoster
      ? pausedAthleteCount
      : Math.max(0, coach.athleteCount - coach.activeAthleteCount),
    finishedAthleteCount,
  };
}

export const adminHandlers = [
  http.get("/api/v1/admin/summary", () => {
    const activeCoaches = mockDb.adminCoaches.filter((c) => c.status === "ACTIVE").length;
    const suspendedCoaches = mockDb.adminCoaches.filter((c) => c.status === "SUSPENDED").length;
    const cancelledCoaches = mockDb.adminCoaches.filter((c) => c.status === "CANCELLED").length;
    const pendingInvites = mockDb.adminCoaches.filter(
      (c) => c.accessStatus === "INVITE_PENDING" && c.status !== "CANCELLED"
    ).length;
    const activeAthletes = mockDb.adminCoaches
      .filter((c) => c.status !== "CANCELLED")
      .reduce((acc, c) => acc + c.activeAthleteCount, 0);

    return HttpResponse.json({
      totalCoaches: mockDb.adminCoaches.filter((c) => c.status !== "CANCELLED").length,
      activeCoaches,
      suspendedCoaches,
      cancelledCoaches,
      pendingInvites,
      activeAthletes,
      adminCount: mockDb.adminAccounts.length,
    });
  }),

  http.get("/api/v1/admin/coaches", ({ request }) => {
    const url = new URL(request.url);
    const status = url.searchParams.get("status") as CoachStatus | null;
    const accessStatus = url.searchParams.get("accessStatus") as CoachAccessStatus | null;
    const search = url.searchParams.get("search")?.trim().toLowerCase() ?? "";
    const includeArchived = url.searchParams.get("includeArchived") === "true";

    const items = mockDb.adminCoaches.filter((c) => {
      if (!includeArchived && c.status === "CANCELLED") return false;
      if (status && c.status !== status) return false;
      if (accessStatus && c.accessStatus !== accessStatus) return false;
      if (
        search &&
        !c.name.toLowerCase().includes(search) &&
        !c.email.toLowerCase().includes(search)
      ) {
        return false;
      }
      return true;
    });

    return HttpResponse.json({ items, total: items.length });
  }),

  http.get("/api/v1/admin/coaches/:coachId", ({ params }) => {
    const coach = mockDb.adminCoaches.find((c) => c.coachId === params.coachId);
    if (!coach || coach.status === "CANCELLED") {
      return HttpResponse.json({ code: "COACH_NOT_FOUND" }, { status: 404 });
    }
    return HttpResponse.json(detailFor(coach));
  }),

  http.get("/api/v1/admin/coaches/:coachId/athletes", ({ params, request }) => {
    const coach = mockDb.adminCoaches.find((c) => c.coachId === params.coachId);
    if (!coach || coach.status === "CANCELLED") {
      return HttpResponse.json({ code: "COACH_NOT_FOUND" }, { status: 404 });
    }
    const status = new URL(request.url).searchParams.get("status");
    const athletes = adminAthletesFor(coach.coachId).filter(
      (athlete) => !status || athlete.status === status
    );
    return HttpResponse.json(athletes);
  }),

  http.post("/api/v1/admin/coaches/:coachId/status", async ({ params, request }) => {
    const coach = mockDb.adminCoaches.find((c) => c.coachId === params.coachId);
    if (!coach) {
      return HttpResponse.json({ code: "COACH_NOT_FOUND" }, { status: 404 });
    }

    const body = (await request.json()) as ChangeStatusBody;
    const target = body.status;
    const reason = body.reason?.trim() ?? "";

    if (!target) {
      return HttpResponse.json(
        { code: "VALIDATION_ERROR", message: "Status é obrigatório." },
        { status: 400 }
      );
    }
    if ((target === "SUSPENDED" || target === "CANCELLED") && !reason) {
      return HttpResponse.json(
        { code: "VALIDATION_ERROR", message: "Motivo é obrigatório para suspender ou arquivar." },
        { status: 400 }
      );
    }

    const valid =
      coach.status === "ACTIVE"
        ? target === "SUSPENDED" || target === "CANCELLED"
        : coach.status === "SUSPENDED"
          ? target === "ACTIVE" || target === "CANCELLED"
          : false;
    if (!valid || target === coach.status) {
      return HttpResponse.json(
        {
          code: "INVALID_COACH_STATUS_TRANSITION",
          message: `Transição de ${coach.status} para ${target} não permitida.`,
        },
        { status: 409 }
      );
    }

    if (target === "CANCELLED") {
      const activeAthletes = adminAthletesFor(coach.coachId).filter(
        (athlete) => athlete.status === "ACTIVE"
      ).length;
      if (activeAthletes > 0) {
        return HttpResponse.json(
          {
            code: "COACH_HAS_ACTIVE_ATHLETES",
            error: `O coach tem ${activeAthletes} atleta(s) ativo(s) e não pode ser arquivado.`,
            activeAthletes,
          },
          { status: 409 }
        );
      }
    }

    coach.status = target;
    if (target === "SUSPENDED" || target === "CANCELLED") {
      coach.accessStatus = "DISABLED";
    } else {
      coach.accessStatus = "ACTIVE";
    }
    coach.inviteExpiresAt = null;

    return HttpResponse.json({
      id: coach.coachId,
      coachId: coach.coachId,
      name: coach.name,
      status: coach.status,
    });
  }),

  http.post("/api/v1/admin/coaches", async ({ request }) => {
    const body = (await request.json()) as CreateCoachBody;
    const name = body.name?.trim() ?? "";
    const email = body.email?.trim().toLowerCase() ?? "";

    if (!name || !email) {
      return HttpResponse.json(
        { code: "VALIDATION_ERROR", message: "Nome e e-mail são obrigatórios." },
        { status: 400 }
      );
    }

    const exists = mockDb.adminCoaches.some((c) => c.email.toLowerCase() === email);
    if (exists) {
      return HttpResponse.json(
        {
          code: "EMAIL_ALREADY_REGISTERED",
          message: "Já existe um usuário cadastrado com este e-mail.",
        },
        { status: 409 }
      );
    }

    const coachId = nextMockId("coach");
    const userId = nextMockId("user");
    const token = `tok_${nextMockId("invite")}`;
    const expiresAt = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString();

    const newCoach: AdminCoach = {
      coachId,
      name,
      email,
      status: "ACTIVE",
      accessStatus: "INVITE_PENDING",
      athleteCount: 0,
      activeAthleteCount: 0,
      createdAt: new Date().toISOString(),
      inviteExpiresAt: expiresAt,
    };

    mockDb.adminCoaches.unshift(newCoach);
    mockDb.coachInvites.unshift({
      token,
      coachId,
      coachName: name,
      email,
      expiresAt,
      status: "PENDING",
    });

    return HttpResponse.json(
      {
        coachId,
        userId,
        name,
        email,
        status: "ACTIVE",
        accessStatus: "INVITE_PENDING",
        invite: { token, expiresAt, emailSent: false },
      },
      { status: 201 }
    );
  }),

  http.post("/api/v1/admin/coaches/:coachId/invites/resend", ({ params }) => {
    const coach = mockDb.adminCoaches.find((c) => c.coachId === params.coachId);
    if (!coach) {
      return HttpResponse.json({ code: "COACH_NOT_FOUND" }, { status: 404 });
    }
    if (coach.accessStatus !== "INVITE_PENDING") {
      return HttpResponse.json(
        { code: "INVITE_NOT_PENDING", message: "O coach não possui convite pendente." },
        { status: 409 }
      );
    }
    const token = `tok_${nextMockId("invite")}`;
    const expiresAt = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString();
    coach.accessStatus = "INVITE_PENDING";
    coach.inviteExpiresAt = expiresAt;
    mockDb.coachInvites = mockDb.coachInvites.filter(
      (invite) => invite.coachId !== coach.coachId
    );
    mockDb.coachInvites.unshift({
      token,
      coachId: coach.coachId,
      coachName: coach.name,
      email: coach.email,
      expiresAt,
      status: "PENDING",
    });
    return HttpResponse.json({ token, expiresAt, emailSent: false });
  }),

  http.delete("/api/v1/admin/coaches/:coachId/invites", ({ params }) => {
    const coach = mockDb.adminCoaches.find((c) => c.coachId === params.coachId);
    if (!coach) {
      return HttpResponse.json({ code: "COACH_NOT_FOUND" }, { status: 404 });
    }
    if (coach.accessStatus !== "INVITE_PENDING") {
      return HttpResponse.json(
        { code: "INVITE_NOT_PENDING", message: "O coach não possui convite pendente." },
        { status: 409 }
      );
    }
    coach.accessStatus = "DISABLED";
    coach.inviteExpiresAt = null;
    return new HttpResponse(null, { status: 204 });
  }),

  http.get("/api/v1/admin/admins", () => {
    return HttpResponse.json(mockDb.adminAccounts.map(withoutPassword));
  }),

  http.post("/api/v1/admin/admins", async ({ request }) => {
    const body = (await request.json()) as CreateAdminBody;
    const username = body.username?.trim() ?? "";
    const email = body.email?.trim().toLowerCase() ?? "";
    const password = body.password ?? "";

    if (!username || !email) {
      return HttpResponse.json(
        { code: "VALIDATION_ERROR", message: "Usuário e e-mail são obrigatórios." },
        { status: 400 }
      );
    }
    if (password.length < 8 || password.length > 72) {
      return HttpResponse.json(
        { code: "INVALID_PASSWORD", message: "Senha deve ter entre 8 e 72 caracteres" },
        { status: 400 }
      );
    }
    if (mockDb.adminAccounts.some((account) => account.username === username)) {
      return HttpResponse.json(
        { code: "USERNAME_IN_USE", message: "Usuário já está em uso." },
        { status: 409 }
      );
    }
    if (
      mockDb.adminAccounts.some(
        (account) => account.email.toLowerCase() === email
      )
    ) {
      return HttpResponse.json(
        { code: "EMAIL_IN_USE", message: "E-mail já está em uso." },
        { status: 409 }
      );
    }

    const account = {
      id: nextMockId("admin"),
      username,
      email,
      enabled: true,
      mustChangePassword: true,
      createdAt: new Date().toISOString(),
      password,
    };
    mockDb.adminAccounts.push(account);
    return HttpResponse.json(withoutPassword(account), { status: 201 });
  }),

  http.put("/api/v1/admin/admins/:userId/password", async ({ params, request }) => {
    const body = (await request.json()) as PasswordBody;
    const newPassword = body.newPassword ?? "";
    if (params.userId === MOCK_ADMIN_CREDENTIALS.id) {
      return HttpResponse.json(
        {
          code: "SELF_PASSWORD_RESET_NOT_ALLOWED",
          message: "O reset é exclusivo para outros administradores.",
        },
        { status: 400 }
      );
    }
    if (newPassword.length < 8 || newPassword.length > 72) {
      return HttpResponse.json(
        { code: "INVALID_PASSWORD", message: "Senha deve ter entre 8 e 72 caracteres" },
        { status: 400 }
      );
    }
    const account = mockDb.adminAccounts.find(
      (item) => item.id === params.userId
    );
    if (!account) {
      return HttpResponse.json(
        { code: "ADMIN_NOT_FOUND", message: "Administrador não encontrado." },
        { status: 404 }
      );
    }
    account.password = newPassword;
    account.mustChangePassword = false;
    return new HttpResponse(null, { status: 204 });
  }),

  http.put("/api/v1/admin/me/password", async ({ request }) => {
    const payload = extractBearerPayload(request);
    if (!payload?.sub) {
      return HttpResponse.json(
        { code: "UNAUTHORIZED", message: "Sessão inválida." },
        { status: 401 }
      );
    }
    const body = (await request.json()) as PasswordBody;
    const newPassword = body.newPassword ?? "";
    const account = mockDb.adminAccounts.find((item) => item.id === payload.sub);
    if (!account) {
      return HttpResponse.json(
        { code: "ADMIN_NOT_FOUND", message: "Administrador não encontrado." },
        { status: 404 }
      );
    }
    if (body.currentPassword !== account.password) {
      return HttpResponse.json(
        {
          code: "INVALID_PASSWORD",
          message: "A senha atual é obrigatória e deve estar correta",
        },
        { status: 400 }
      );
    }
    if (newPassword.length < 8 || newPassword.length > 72) {
      return HttpResponse.json(
        { code: "INVALID_PASSWORD", message: "Senha deve ter entre 8 e 72 caracteres" },
        { status: 400 }
      );
    }
    if (newPassword.toLowerCase() === "procoach") {
      return HttpResponse.json(
        { code: "INVALID_PASSWORD", message: "A senha padrão procoach não pode ser reutilizada" },
        { status: 400 }
      );
    }

    account.password = newPassword;
    account.mustChangePassword = false;
    const accessToken = createMockJwt({
      sub: account.id,
      role: "ADMIN",
      email: account.email,
      name: account.username,
      mustChangePassword: false,
    });
    return HttpResponse.json({
      accessToken,
      refreshToken: `mock-refresh-${account.id}`,
      tokenType: "Bearer",
      role: "ADMIN",
      mustChangePassword: false,
    });
  }),
];
