import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import { setupServer } from "msw/node";
import { decodeJwtPayload } from "@/lib/jwt";
import { handlers } from "./handlers";
import {
  MOCK_ADMIN_CREDENTIALS,
  MOCK_ARCHIVED_COACH_ID,
  MOCK_ATHLETE_CREDENTIALS,
  MOCK_COACH_CREDENTIALS,
  MOCK_PENDING_COACH_ID,
  MOCK_SUSPENDED_COACH_ID,
  mockDb,
  resetMockDb,
} from "./db";

const server = setupServer(...handlers);

beforeAll(() => server.listen({ onUnhandledFrame: "error" }));
afterEach(() => {
  server.resetHandlers();
  resetMockDb();
});
afterAll(() => server.close());

type FetchOptions = {
  method?: string;
  body?: string;
  headers?: Record<string, string>;
};

async function jsonFetch<T>(url: string, init?: FetchOptions): Promise<{ status: number; data: T }> {
  const origin =
    typeof window !== "undefined" && window.location?.origin && window.location.origin !== "null"
      ? window.location.origin
      : "http://localhost";
  const response = await fetch(`${origin}${url}`, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {}),
    },
  });
  const text = await response.text();
  const data = (text ? JSON.parse(text) : null) as T;
  return { status: response.status, data };
}

describe("MSW mock layer", () => {
  it("resetMockDb() restores initial seed state after mutations", async () => {
    expect(mockDb.coaches).toHaveLength(4);
    expect(mockDb.adminAccounts).toHaveLength(2);
    expect(mockDb.athletes).toHaveLength(6);

    const created = await jsonFetch<{ id: string; coachId: string }>("/api/v1/athletes", {
      method: "POST",
      body: JSON.stringify({
        name: "Atleta Temporário",
        email: "temp@procoach.app",
        sex: "MALE",
        birthDate: "1994-05-10",
        height: 175,
        weight: 78,
        goal: "MAINTENANCE",
      }),
    });

    expect(created.status).toBe(201);
    expect(created.data.coachId).toBe(MOCK_COACH_CREDENTIALS.id);
    expect(mockDb.athletes).toHaveLength(7);

    const createdCoach = await jsonFetch<{ coachId: string }>("/api/v1/admin/coaches", {
      method: "POST",
      body: JSON.stringify({ name: "Coach Temp", email: "coach.temp@procoach.app" }),
    });
    expect(createdCoach.status).toBe(201);
    expect(mockDb.coaches).toHaveLength(5);

    resetMockDb();
    expect(mockDb.athletes).toHaveLength(6);
    expect(mockDb.coaches).toHaveLength(4);
    expect(mockDb.adminAccounts).toHaveLength(2);
    expect(mockDb.currentCoachId).toBe(MOCK_COACH_CREDENTIALS.id);
  });

  it("authenticates coach and athlete with decodable JWTs and /auth/me", async () => {
    const coachLogin = await jsonFetch<{ accessToken: string }>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({
        email: MOCK_COACH_CREDENTIALS.email,
        password: "secret",
      }),
    });
    expect(coachLogin.status).toBe(200);
    expect(decodeJwtPayload(coachLogin.data.accessToken)?.role).toBe("COACH");

    const athleteLogin = await jsonFetch<{ accessToken: string }>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({
        email: MOCK_ATHLETE_CREDENTIALS.email,
        password: "secret",
      }),
    });
    expect(athleteLogin.status).toBe(200);
    const athletePayload = decodeJwtPayload(athleteLogin.data.accessToken);
    expect(athletePayload?.role).toBe("ATHLETE");
    expect(athletePayload?.athleteId).toBe(MOCK_ATHLETE_CREDENTIALS.athleteId);

    const me = await jsonFetch<{ role: string; athleteId?: string }>("/api/v1/auth/me", {
      headers: { Authorization: `Bearer ${athleteLogin.data.accessToken}` },
    });
    expect(me.status).toBe(200);
    expect(me.data.role).toBe("ATHLETE");
    expect(me.data.athleteId).toBe(MOCK_ATHLETE_CREDENTIALS.athleteId);

    const invalid = await jsonFetch<{ code: string }>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ email: MOCK_COACH_CREDENTIALS.email, password: "wrong" }),
    });
    expect(invalid.status).toBe(401);
  });

  it("enforces athlete invite conflicts (409) and revocation", async () => {
    const lucasId = MOCK_ATHLETE_CREDENTIALS.athleteId;
    const conflictCredential = await jsonFetch<{ code: string }>("/api/v1/auth/invites", {
      method: "POST",
      body: JSON.stringify({ athleteId: lucasId, email: "novo@procoach.app" }),
    });
    expect(conflictCredential.status).toBe(409);
    expect(conflictCredential.data.code).toBe("ATHLETE_HAS_CREDENTIAL");

    const rafaelId = mockDb.athletes[2].id;
    const conflictEmail = await jsonFetch<{ code: string }>("/api/v1/auth/invites", {
      method: "POST",
      body: JSON.stringify({ athleteId: rafaelId, email: MOCK_ATHLETE_CREDENTIALS.email }),
    });
    expect(conflictEmail.status).toBe(409);
    expect(conflictEmail.data.code).toBe("EMAIL_IN_USE");

    const createdInvite = await jsonFetch<{ invitePath: string }>("/api/v1/auth/invites", {
      method: "POST",
      body: JSON.stringify({ athleteId: rafaelId, email: "rafael.novo@procoach.app" }),
    });
    expect(createdInvite.status).toBe(201);
    expect(createdInvite.data.invitePath).toMatch(/^\/convite\//);

    const invitesList = await jsonFetch<Array<{ id: string; status: string }>>(
      `/api/v1/athletes/${rafaelId}/invites`
    );
    expect(invitesList.data[0].status).toBe("PENDING");

    const revoked = await jsonFetch<{ status: string }>(
      `/api/v1/athletes/${rafaelId}/invites/${invitesList.data[0].id}/revoke`,
      { method: "POST" }
    );
    expect(revoked.status).toBe(200);
    expect(revoked.data.status).toBe("REVOKED");
  });

  it("freezes previous diet version on new version, enforces athlete APPROVED rule, and returns 409 energy-balance without assessment", async () => {
    const lucasId = MOCK_ATHLETE_CREDENTIALS.athleteId;
    const marianaId = mockDb.athletes[1].id;

    // Atleta sem dieta aprovada recebe 404
    const marianaDiet = await jsonFetch<{ message: string }>(
      `/api/v1/diets?athleteId=${marianaId}`
    );
    expect(marianaDiet.status).toBe(404);

    // Atleta sem avaliação recebe 409 no balanço energético
    const marianaEnergy = await jsonFetch<{ code: string }>(
      `/api/v1/diets/energy-balance?athleteId=${marianaId}`
    );
    expect(marianaEnergy.status).toBe(409);

    // Nova versão congela a v2 anterior (readOnly: true)
    const newVersion = await jsonFetch<{ id: string; version: number; readOnly: boolean }>(
      "/api/v1/diets/diet-lucas-v2/versions",
      {
        method: "POST",
        body: JSON.stringify({
          objective: "HYPERTROPHY",
          calories: 3100,
          protein: 210,
          carbohydrates: 400,
          fat: 73,
          changeReason: "Progressão calórica",
        }),
      }
    );
    expect(newVersion.status).toBe(201);
    expect(newVersion.data.version).toBe(3);
    expect(newVersion.data.readOnly).toBe(false);

    const oldVersion = mockDb.diets.find((item) => item.id === "diet-lucas-v2");
    expect(oldVersion?.readOnly).toBe(true);

    // Lucas tem avaliação, logo o balanço energético responde 200
    const lucasEnergy = await jsonFetch<{ dietId: string; calories: number }>(
      `/api/v1/diets/energy-balance?athleteId=${lucasId}`
    );
    expect(lucasEnergy.status).toBe(200);
    expect(lucasEnergy.data.calories).toBe(3100);

    // CRUD de refeições e itens (PR #133): retorna ApiDiet com totals recalculados
    const addedMeal = await jsonFetch<{
      id: string;
      meals: Array<{ id: string; name: string; items: Array<{ id: string }> }>;
      totals: { calories: number };
    }>(`/api/v1/diets/${newVersion.data.id}/meals`, {
      method: "POST",
      body: JSON.stringify({ name: "Ceia", order: 4, time: "22:00" }),
    });
    expect(addedMeal.status).toBe(201);
    const createdMeal = addedMeal.data.meals.find((m) => m.name === "Ceia");
    expect(createdMeal).toBeDefined();

    const addedItem = await jsonFetch<{
      meals: Array<{ id: string; items: Array<{ id: string; name: string }> }>;
      totals: { calories: number };
    }>(`/api/v1/diets/${newVersion.data.id}/meals/${createdMeal!.id}/items`, {
      method: "POST",
      body: JSON.stringify({
        name: "Caseína",
        source: "CUSTOM",
        kind: "SUPPLEMENT_CALORIC",
        state: "RAW",
        quantityG: 30,
        calories: 110,
        protein: 24,
        carbohydrates: 2,
        fat: 0.5,
      }),
    });
    expect(addedItem.status).toBe(201);
    expect(addedItem.data.totals.calories).toBe(1355);

    // T-123: conversão de quantityUnit/quantityValue -> quantityG + snapshot de foodGroup + duplicação de refeição
    const addedUnitItem = await jsonFetch<{
      meals: Array<{
        id: string;
        items: Array<{
          id: string;
          name: string;
          quantityG: number;
          quantityUnit?: string;
          quantityValue?: number;
          foodGroup?: string | null;
        }>;
      }>;
      totals: { calories: number };
    }>(`/api/v1/diets/${newVersion.data.id}/meals/${createdMeal!.id}/items`, {
      method: "POST",
      body: JSON.stringify({
        foodId: "food-taco-aveia",
        name: "Aveia, flocos, crua",
        source: "TACO",
        kind: "FOOD",
        state: "RAW",
        quantityUnit: "TABLESPOON",
        quantityValue: 2,
        calories: 118.2,
        protein: 4.2,
        carbohydrates: 20,
        fat: 2.6,
      }),
    });
    expect(addedUnitItem.status).toBe(201);
    const unitMeal = addedUnitItem.data.meals.find((m) => m.id === createdMeal!.id);
    const aveiaItem = unitMeal?.items.find((i) => i.name === "Aveia, flocos, crua");
    expect(aveiaItem?.quantityG).toBe(30);
    expect(aveiaItem?.quantityUnit).toBe("TABLESPOON");
    expect(aveiaItem?.quantityValue).toBe(2);
    expect(aveiaItem?.foodGroup).toBe("Cereais e derivados");

    const duplicatedMeal = await jsonFetch<{
      meals: Array<{ id: string; name: string; items: Array<{ id: string; name: string }> }>;
      totals: { calories: number };
    }>(`/api/v1/diets/${newVersion.data.id}/meals/${createdMeal!.id}/duplicate`, {
      method: "POST",
      body: JSON.stringify({ name: "Ceia pós-treino", time: "23:00" }),
    });
    expect(duplicatedMeal.status).toBe(201);
    const cloned = duplicatedMeal.data.meals.find((m) => m.name === "Ceia pós-treino");
    expect(cloned).toBeDefined();
    expect(cloned?.items).toHaveLength(2);
    expect(duplicatedMeal.data.totals.calories).toBe(1701.4);

    // Versão congelada (readOnly: true) bloqueia edição de refeições com 409
    const frozenMutation = await jsonFetch<{ message: string }>(
      "/api/v1/diets/diet-lucas-v2/meals",
      {
        method: "POST",
        body: JSON.stringify({ name: "Bloqueada", order: 5 }),
      }
    );
    expect(frozenMutation.status).toBe(409);
  });

  it("supports assessments creation, training versioning, and notifications read state", async () => {
    const lucasId = MOCK_ATHLETE_CREDENTIALS.athleteId;

    const assess = await jsonFetch<{ metrics: { imc: number; weightChangeKg: number } }>(
      "/api/v1/assessments",
      {
        method: "POST",
        body: JSON.stringify({
          athleteId: lucasId,
          assessmentDate: "2026-11-10",
          weightKg: 84.0,
          heightCm: 178,
        }),
      }
    );
    expect(assess.status).toBe(201);
    expect(assess.data.metrics.weightChangeKg).toBe(1.5);

    const clonedPlan = await jsonFetch<{ id: string; version: number }>(
      "/api/v1/training/plans/plan-lucas-v2/versions",
      {
        method: "POST",
        body: JSON.stringify({
          newName: "Upper / Lower v3",
          newDescription: "Novo bloco",
          copySessions: true,
        }),
      }
    );
    expect(clonedPlan.status).toBe(201);
    expect(clonedPlan.data.version).toBe(3);

    const sessions = await jsonFetch<Array<{ id: string }>>(
      `/api/v1/training/trainings/athlete/${lucasId}?planId=${clonedPlan.data.id}`
    );
    expect(sessions.data).toHaveLength(2);

    const scheduleUpdate = await jsonFetch<{ microcycles: Array<{ weekNumber: number }> }>(
      "/api/v1/training/periodizations/per-lucas-1/schedule",
      {
        method: "PUT",
        body: JSON.stringify({
          microcycles: [{ weekNumber: 1, type: "SHOCK", notes: "Foco força" }],
          weeklySplits: null,
        }),
      }
    );
    expect(scheduleUpdate.status).toBe(200);
    expect(scheduleUpdate.data.microcycles).toHaveLength(1);

    const generated = await jsonFetch<Array<{ id: string }>>(
      `/api/v1/training/plans/${clonedPlan.data.id}/generate-weeks`,
      {
        method: "POST",
        body: JSON.stringify({ fromWeek: 1, toWeek: 3 }),
      }
    );
    expect(generated.status).toBe(201);
    expect(generated.data.length).toBeGreaterThan(0);

    const readAll = await jsonFetch<{ marked: number }>("/api/v1/notifications/read-all", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${
          (
            await jsonFetch<{ accessToken: string }>("/api/v1/auth/login", {
              method: "POST",
              body: JSON.stringify({
                email: MOCK_ATHLETE_CREDENTIALS.email,
                password: "secret",
              }),
            })
          ).data.accessToken
        }`,
      },
    });
    expect(readAll.status).toBe(200);
    expect(readAll.data.marked).toBe(2);

    const createdDiet = await jsonFetch<{
      id: string;
      warnings: Array<{ code: string; severity: string }>;
    }>("/api/v1/diets", {
      method: "POST",
      body: JSON.stringify({
        athleteId: lucasId,
        objective: "CUTTING",
        calories: 1400,
        protein: 100,
        carbohydrates: 0,
        fat: 30,
      }),
    });
    expect(createdDiet.status).toBe(201);
    expect(createdDiet.data.warnings.map((w) => w.code)).toEqual(
      expect.arrayContaining(["ZERO_CARBOHYDRATE", "MACRO_CALORIE_MISMATCH"])
    );

    const createdExercise = await jsonFetch<{ id: string; version: number; name: string }>(
      "/api/v1/library/exercises",
      {
        method: "POST",
        body: JSON.stringify({
          name: "Elevação lateral com halteres",
          muscleGroups: ["OMBROS"],
          equipment: "HALTERES",
          execution: "Eleve os braços até a linha dos ombros.",
          commonErrors: ["Usar impulso"],
        }),
      }
    );
    expect(createdExercise.status).toBe(201);
    expect(createdExercise.data.version).toBe(1);

    const updatedExercise = await jsonFetch<{ id: string; version: number }>(
      `/api/v1/library/exercises/${createdExercise.data.id}`,
      {
        method: "PUT",
        body: JSON.stringify({
          name: "Elevação lateral controlada",
          muscleGroups: ["OMBROS"],
          equipment: "HALTERES",
          execution: "Controle excêntrico de 2 segundos.",
        }),
      }
    );
    expect(updatedExercise.status).toBe(200);
    expect(updatedExercise.data.version).toBe(2);
    expect(updatedExercise.data.id).not.toBe(createdExercise.data.id);

    const foodsSearch = await jsonFetch<{
      content: Array<{ id: string; name: string }>;
      totalElements: number;
    }>("/api/v1/foods?query=frango");
    expect(foodsSearch.status).toBe(200);
    expect(foodsSearch.data.totalElements).toBeGreaterThanOrEqual(1);
    expect(foodsSearch.data.content[0].name).toContain("frango");
  });

  it("enforces invite-only auth, admin login by username/email, RBAC and PASSWORD_CHANGE_REQUIRED", async () => {
    // Cadastro público de coach não existe mais (BR-ADM-09)
    const publicRegister = await jsonFetch<{ code: string }>("/api/v1/auth/register", {
      method: "POST",
      body: JSON.stringify({
        name: "Coach Público",
        email: "publico@procoach.app",
        password: "password123",
      }),
    });
    expect(publicRegister.status).toBe(404);

    // Coach suspenso, arquivado ou com convite pendente não consegue logar (BR-ADM-03/05)
    for (const blockedEmail of [
      "bruno.cavalcanti@tracklab.io",
      "maria.albuquerque@alta-performance.com.br",
      "eduardo.rocha@legado-esporte.com",
    ]) {
      const blocked = await jsonFetch<{ code: string }>("/api/v1/auth/login", {
        method: "POST",
        body: JSON.stringify({ email: blockedEmail, password: "any-password" }),
      });
      expect(blocked.status).toBe(401);
    }

    // Admin autentica por username ("admin") e /auth/me reflete ROLE_ADMIN
    const adminLogin = await jsonFetch<{ accessToken: string; refreshToken: string }>(
      "/api/v1/auth/login",
      {
        method: "POST",
        body: JSON.stringify({
          email: MOCK_ADMIN_CREDENTIALS.username,
          password: "procoach",
        }),
      }
    );
    expect(adminLogin.status).toBe(200);
    expect(decodeJwtPayload(adminLogin.data.accessToken)?.role).toBe("ADMIN");

    const adminMe = await jsonFetch<{ role: string; email: string }>("/api/v1/auth/me", {
      headers: { Authorization: `Bearer ${adminLogin.data.accessToken}` },
    });
    expect(adminMe.status).toBe(200);
    expect(adminMe.data.role).toBe("ADMIN");
    expect(adminMe.data.email).toBe(MOCK_ADMIN_CREDENTIALS.email);

    // Admin não acessa endpoints clínicos de coach (BR-ADM-02)
    const adminClinical = await jsonFetch<{ code: string }>("/api/v1/athletes", {
      headers: { Authorization: `Bearer ${adminLogin.data.accessToken}` },
    });
    expect(adminClinical.status).toBe(403);

    // Coach não acessa /api/v1/admin/** (BR-ADM-01)
    const coachLogin = await jsonFetch<{ accessToken: string }>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ email: MOCK_COACH_CREDENTIALS.email, password: "secret" }),
    });
    const coachAdminCall = await jsonFetch<{ code: string }>("/api/v1/admin/coaches", {
      headers: { Authorization: `Bearer ${coachLogin.data.accessToken}` },
    });
    expect(coachAdminCall.status).toBe(403);

    // Admin com mustChangePassword=true recebe 403 PASSWORD_CHANGE_REQUIRED até trocar a senha
    const pendingAdminLogin = await jsonFetch<{
      accessToken: string;
      refreshToken: string;
      mustChangePassword: boolean;
    }>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ email: "beatriz.admin", password: "senha-inicial" }),
    });
    expect(pendingAdminLogin.status).toBe(200);
    expect(pendingAdminLogin.data.mustChangePassword).toBe(true);

    const blockedUntilChange = await jsonFetch<{ code: string }>("/api/v1/admin/coaches", {
      headers: { Authorization: `Bearer ${pendingAdminLogin.data.accessToken}` },
    });
    expect(blockedUntilChange.status).toBe(403);
    expect(blockedUntilChange.data.code).toBe("PASSWORD_CHANGE_REQUIRED");

    // Reutilizar a senha default "procoach" é bloqueado (BR-ADM-12)
    const reuseDefault = await jsonFetch<{ code: string }>("/api/v1/admin/me/password", {
      method: "PUT",
      headers: { Authorization: `Bearer ${pendingAdminLogin.data.accessToken}` },
      body: JSON.stringify({ currentPassword: "senha-inicial", newPassword: "procoach" }),
    });
    expect(reuseDefault.status).toBe(400);

    // Troca válida libera o painel e invalida refresh token antigo
    const changed = await jsonFetch<{ accessToken: string; mustChangePassword: boolean }>(
      "/api/v1/admin/me/password",
      {
        method: "PUT",
        headers: { Authorization: `Bearer ${pendingAdminLogin.data.accessToken}` },
        body: JSON.stringify({
          currentPassword: "senha-inicial",
          newPassword: "nova-senha-segura-2026",
        }),
      }
    );
    expect(changed.status).toBe(200);
    expect(changed.data.mustChangePassword).toBe(false);

    const unlocked = await jsonFetch<{ items: unknown[] }>("/api/v1/admin/coaches", {
      headers: { Authorization: `Bearer ${changed.data.accessToken}` },
    });
    expect(unlocked.status).toBe(200);

    const oldRefresh = await jsonFetch<{ code: string }>("/api/v1/auth/refresh", {
      method: "POST",
      body: JSON.stringify({ refreshToken: pendingAdminLogin.data.refreshToken }),
    });
    expect(oldRefresh.status).toBe(401);
  });

  it("isolates athlete rosters by coachId across multiple coaches and reflects them in admin APIs", async () => {
    const adminLogin = await jsonFetch<{ accessToken: string }>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ email: "admin", password: "procoach" }),
    });
    const adminHeaders = { Authorization: `Bearer ${adminLogin.data.accessToken}` };

    // Summary agrega coaches não arquivados (3) e atletas ativos (2 do Vinícius + 1 do Bruno = 3)
    const summary = await jsonFetch<{
      totalCoaches: number;
      activeCoaches: number;
      suspendedCoaches: number;
      cancelledCoaches: number;
      pendingInvites: number;
      activeAthletes: number;
      adminCount: number;
    }>("/api/v1/admin/summary", { headers: adminHeaders });
    expect(summary.status).toBe(200);
    expect(summary.data).toEqual({
      totalCoaches: 3,
      activeCoaches: 2,
      suspendedCoaches: 1,
      cancelledCoaches: 1,
      pendingInvites: 1,
      activeAthletes: 3,
      adminCount: 2,
    });

    // Vinícius autenticado vê apenas os seus 3 atletas (não os do Bruno)
    const coachLogin = await jsonFetch<{ accessToken: string }>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ email: MOCK_COACH_CREDENTIALS.email, password: "secret" }),
    });
    const coachHeaders = { Authorization: `Bearer ${coachLogin.data.accessToken}` };
    const coachRoster = await jsonFetch<Array<{ id: string; coachId: string }>>(
      "/api/v1/athletes",
      { headers: coachHeaders }
    );
    expect(coachRoster.status).toBe(200);
    expect(coachRoster.data).toHaveLength(3);
    expect(coachRoster.data.every((a) => a.coachId === MOCK_COACH_CREDENTIALS.id)).toBe(true);

    // Vinícius não consegue acessar ficha de atleta do Bruno (403)
    const brunoAthletes = await jsonFetch<Array<{ athleteId: string; name: string }>>(
      `/api/v1/admin/coaches/${MOCK_SUSPENDED_COACH_ID}/athletes`,
      { headers: adminHeaders }
    );
    expect(brunoAthletes.status).toBe(200);
    expect(brunoAthletes.data).toHaveLength(2);
    expect(brunoAthletes.data.map((a) => a.name)).toEqual(["Camila Andrade", "Diego Ferreira"]);

    const crossTenant = await jsonFetch<{ code: string }>(
      `/api/v1/athletes/${brunoAthletes.data[0].athleteId}`,
      { headers: coachHeaders }
    );
    expect(crossTenant.status).toBe(403);

    // Admin cria novo coach, convite é aceito e novo coach gerencia sua própria carteira vazia
    const createdCoach = await jsonFetch<{
      coachId: string;
      invite: { token: string };
    }>("/api/v1/admin/coaches", {
      method: "POST",
      headers: adminHeaders,
      body: JSON.stringify({ name: "Carla Coach", email: "carla.coach@procoach.app" }),
    });
    expect(createdCoach.status).toBe(201);

    const accepted = await jsonFetch<{ accessToken: string }>(
      `/api/v1/auth/coach-invites/${createdCoach.data.invite.token}/accept`,
      {
        method: "POST",
        body: JSON.stringify({ password: "senha-carla-123" }),
      }
    );
    expect(accepted.status).toBe(200);

    // Convite é de uso único: reuso responde 404
    const reuseInvite = await jsonFetch<{ code: string }>(
      `/api/v1/auth/coach-invites/${createdCoach.data.invite.token}`
    );
    expect(reuseInvite.status).toBe(404);

    // Novo coach começa com carteira vazia e cadastra atleta próprio
    const carlaHeaders = { Authorization: `Bearer ${accepted.data.accessToken}` };
    const initialCarlaAthletes = await jsonFetch<unknown[]>("/api/v1/athletes", {
      headers: carlaHeaders,
    });
    expect(initialCarlaAthletes.data).toHaveLength(0);

    const newAthlete = await jsonFetch<{ id: string; coachId: string }>("/api/v1/athletes", {
      method: "POST",
      headers: carlaHeaders,
      body: JSON.stringify({
        name: "Atleta da Carla",
        sex: "FEMALE",
        birthDate: "1997-02-14",
        height: 164,
        weight: 59,
        goal: "HYPERTROPHY",
      }),
    });
    expect(newAthlete.status).toBe(201);
    expect(newAthlete.data.coachId).toBe(createdCoach.data.coachId);

    // Admin enxerga o atleta no detalhe da Carla (visão operacional)
    const adminCarlaAthletes = await jsonFetch<Array<{ name: string; goal: string }>>(
      `/api/v1/admin/coaches/${createdCoach.data.coachId}/athletes`,
      { headers: adminHeaders }
    );
    expect(adminCarlaAthletes.status).toBe(200);
    expect(adminCarlaAthletes.data).toHaveLength(1);
    expect(adminCarlaAthletes.data[0]).toMatchObject({
      name: "Atleta da Carla",
      goal: "HYPERTROPHY",
    });

    // Revogar convite pendente da Maria invalida o token anterior (404)
    const revoked = await jsonFetch<null>(
      `/api/v1/admin/coaches/${MOCK_PENDING_COACH_ID}/invites`,
      { method: "DELETE", headers: adminHeaders }
    );
    expect(revoked.status).toBe(204);

    const mariaPreviewAfterRevoke = await jsonFetch<{ code: string }>(
      "/api/v1/auth/coach-invites/mock-coach-invite-maria"
    );
    expect(mariaPreviewAfterRevoke.status).toBe(404);

    // Coach arquivado não pode voltar a ACTIVE (409)
    const reactivateArchived = await jsonFetch<{ code: string }>(
      `/api/v1/admin/coaches/${MOCK_ARCHIVED_COACH_ID}/status`,
      {
        method: "POST",
        headers: adminHeaders,
        body: JSON.stringify({ status: "ACTIVE", reason: "Tentativa inválida" }),
      }
    );
    expect(reactivateArchived.status).toBe(409);
    expect(reactivateArchived.data.code).toBe("INVALID_COACH_STATUS_TRANSITION");
  });
});
