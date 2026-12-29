import { http, HttpResponse } from "msw";
import type {
  ActivityBlock,
  AddActivityBlockPayload,
  AddExercisePayload,
  Exercise,
  ExercisePrescription,
  Microcycle,
  MuscleGroup,
  Periodization,
  SaveExercisePayload,
  TrainingPlan,
  TrainingSession,
  TrainingStatus,
  UpdateExercisePrescriptionPayload,
  WeeklySplit,
} from "@/lib/training";
import { mockDb, nextMockId } from "../db";

type CreatePeriodizationBody = {
  athleteId: string;
  name: string;
  description: string;
  startDate: string;
  endDate: string;
};

type CreatePlanBody = {
  athleteId: string;
  periodizationId: string;
  name: string;
  description: string;
};

type CreatePlanVersionBody = {
  newName: string;
  newDescription: string;
  copySessions?: boolean;
};

type CreateSessionBody = {
  athleteId: string;
  periodizationId: string;
  planId: string;
  name: string;
  description: string;
  weekNumber: number;
  dayOfWeek: number;
};

type TransitionBody = {
  targetStatus: TrainingStatus;
};

type ReorderBody = {
  orderedPrescriptionIds: string[];
};

export const trainingHandlers = [
  http.get("/api/v1/library/exercises", ({ request }) => {
    const url = new URL(request.url);
    const name = url.searchParams.get("name")?.trim().toLowerCase() ?? "";
    const muscleGroup = url.searchParams.get("muscleGroup") as MuscleGroup | null;

    const list = mockDb.exercises.filter((exercise) => {
      if (exercise.superseded) return false;
      if (name && !exercise.name.toLowerCase().includes(name)) return false;
      if (muscleGroup && !exercise.muscleGroups.includes(muscleGroup)) return false;
      return true;
    });

    return HttpResponse.json(list);
  }),

  http.post("/api/v1/library/exercises", async ({ request }) => {
    const body = (await request.json()) as SaveExercisePayload;
    if (!body.name?.trim() || !body.muscleGroups?.length || !body.equipment || !body.execution?.trim()) {
      return HttpResponse.json({ message: "Campos obrigatórios ausentes." }, { status: 400 });
    }
    const created: Exercise = {
      id: nextMockId("ex"),
      name: body.name.trim(),
      muscleGroups: body.muscleGroups,
      equipment: body.equipment,
      execution: body.execution.trim(),
      commonErrors: body.commonErrors ?? [],
      progressions: body.progressions ?? [],
      regressions: body.regressions ?? [],
      contraindications: body.contraindications ?? [],
      references: body.references ?? [],
      version: 1,
      superseded: false,
    };
    mockDb.exercises.push(created);
    return HttpResponse.json(created, { status: 201 });
  }),

  http.put("/api/v1/library/exercises/:id", async ({ params, request }) => {
    const current = mockDb.exercises.find((item) => item.id === params.id);
    if (!current) {
      return HttpResponse.json({ message: "Exercício não encontrado." }, { status: 404 });
    }
    if (current.superseded) {
      return HttpResponse.json(
        { message: "Versão já substituída: edite a versão corrente." },
        { status: 409 }
      );
    }
    const body = (await request.json()) as SaveExercisePayload;
    if (!body.name?.trim() || !body.muscleGroups?.length || !body.equipment || !body.execution?.trim()) {
      return HttpResponse.json({ message: "Campos obrigatórios ausentes." }, { status: 400 });
    }
    current.superseded = true;
    const nextVersion: Exercise = {
      id: nextMockId("ex"),
      name: body.name.trim(),
      muscleGroups: body.muscleGroups,
      equipment: body.equipment,
      execution: body.execution.trim(),
      commonErrors: body.commonErrors ?? [],
      progressions: body.progressions ?? [],
      regressions: body.regressions ?? [],
      contraindications: body.contraindications ?? [],
      references: body.references ?? [],
      version: current.version + 1,
      superseded: false,
    };
    mockDb.exercises.push(nextVersion);

    // Atualiza prescrições existentes apontando para a versão antiga (T-069)
    for (const session of mockDb.sessions) {
      for (const presc of session.exercises) {
        if (presc.exerciseId === current.id) {
          presc.newerVersionAvailable = true;
          presc.currentExerciseId = nextVersion.id;
        }
      }
    }

    return HttpResponse.json(nextVersion);
  }),

  http.get("/api/v1/library/exercises/:id", ({ params }) => {
    const exercise = mockDb.exercises.find((item) => item.id === params.id);
    if (!exercise) {
      return HttpResponse.json({ message: "Exercício não encontrado." }, { status: 404 });
    }
    return HttpResponse.json(exercise);
  }),

  http.get("/api/v1/training/periodizations/athlete/:athleteId", ({ params }) => {
    const list = mockDb.periodizations.filter(
      (item) => item.athleteId === params.athleteId && !item.deleted
    );
    return HttpResponse.json(list);
  }),

  http.post("/api/v1/training/periodizations", async ({ request }) => {
    const body = (await request.json()) as CreatePeriodizationBody;
    const created: Periodization = {
      id: nextMockId("per"),
      athleteId: body.athleteId,
      name: body.name,
      description: body.description || null,
      startDate: body.startDate || null,
      endDate: body.endDate || null,
      status: "ACTIVE",
      totalWeeks: 4,
      microcycles: [],
      weeklySplits: [],
      deleted: false,
    };
    mockDb.periodizations.push(created);
    return HttpResponse.json(created, { status: 201 });
  }),

  http.put("/api/v1/training/periodizations/:id/schedule", async ({ params, request }) => {
    const body = (await request.json()) as {
      microcycles: Microcycle[] | null;
      weeklySplits: WeeklySplit[] | null;
    };
    const periodization = mockDb.periodizations.find(
      (item) => item.id === params.id && !item.deleted
    );
    if (!periodization) {
      return HttpResponse.json({ message: "Periodização não encontrada." }, { status: 404 });
    }
    if (body.microcycles !== null) {
      periodization.microcycles = body.microcycles;
    }
    if (body.weeklySplits !== null) {
      periodization.weeklySplits = body.weeklySplits;
    }
    return HttpResponse.json(periodization);
  }),

  http.get("/api/v1/training/plans/athlete/:athleteId", ({ params }) => {
    const list = mockDb.plans.filter(
      (item) => item.athleteId === params.athleteId && !item.deleted
    );
    return HttpResponse.json(list);
  }),

  http.post("/api/v1/training/plans", async ({ request }) => {
    const body = (await request.json()) as CreatePlanBody;
    const now = new Date().toISOString();
    const created: TrainingPlan = {
      id: nextMockId("plan"),
      athleteId: body.athleteId,
      periodizationId: body.periodizationId,
      name: body.name,
      description: body.description || null,
      version: 1,
      previousVersionId: null,
      status: "DRAFT",
      createdAt: now,
      updatedAt: now,
      deleted: false,
    };
    mockDb.plans.push(created);
    return HttpResponse.json(created, { status: 201 });
  }),

  http.post("/api/v1/training/plans/:planId/versions", async ({ params, request }) => {
    const body = (await request.json()) as CreatePlanVersionBody;
    const source = mockDb.plans.find((item) => item.id === params.planId && !item.deleted);
    if (!source) {
      return HttpResponse.json({ message: "Plano de origem não encontrado." }, { status: 404 });
    }

    const highestVersion = mockDb.plans
      .filter((item) => item.athleteId === source.athleteId && !item.deleted)
      .reduce((max, item) => Math.max(max, item.version), 0);

    const now = new Date().toISOString();
    const created: TrainingPlan = {
      id: nextMockId("plan"),
      athleteId: source.athleteId,
      periodizationId: source.periodizationId,
      name: body.newName || source.name,
      description: body.newDescription ?? source.description,
      version: highestVersion + 1,
      previousVersionId: source.id,
      status: "DRAFT",
      createdAt: now,
      updatedAt: now,
      deleted: false,
    };
    mockDb.plans.push(created);

    if (body.copySessions !== false) {
      const sourceSessions = mockDb.sessions.filter(
        (session) => session.planId === source.id && !session.deleted
      );
      for (const session of sourceSessions) {
        const clonedSession: TrainingSession = {
          ...session,
          id: nextMockId("sess"),
          planId: created.id,
          status: "DRAFT",
          exercises: session.exercises.map((exercise) => ({
            ...exercise,
            id: nextMockId("presc"),
          })),
        };
        mockDb.sessions.push(clonedSession);
      }
    }

    return HttpResponse.json(created, { status: 201 });
  }),

  http.post("/api/v1/training/plans/:planId/transition", async ({ params, request }) => {
    const body = (await request.json()) as TransitionBody;
    const plan = mockDb.plans.find((item) => item.id === params.planId && !item.deleted);
    if (!plan) {
      return HttpResponse.json({ message: "Plano não encontrado." }, { status: 404 });
    }
    plan.status = body.targetStatus;
    plan.updatedAt = new Date().toISOString();
    return HttpResponse.json(plan);
  }),

  http.post("/api/v1/training/plans/:planId/generate-weeks", async ({ params, request }) => {
    const body = ((await request.json().catch(() => ({}))) ?? {}) as {
      fromWeek?: number;
      toWeek?: number;
    };
    const plan = mockDb.plans.find((item) => item.id === params.planId && !item.deleted);
    if (!plan) {
      return HttpResponse.json({ message: "Plano não encontrado." }, { status: 404 });
    }
    const periodization = mockDb.periodizations.find(
      (item) => item.id === plan.periodizationId && !item.deleted
    );
    const totalWeeks = periodization?.totalWeeks ?? 4;
    const fromWeek = body.fromWeek ?? 1;
    const toWeek = body.toWeek ?? totalWeeks;

    const existingSessions = mockDb.sessions.filter(
      (item) => item.planId === plan.id && !item.deleted
    );
    const templateWeek = existingSessions.length
      ? Math.min(...existingSessions.map((item) => item.weekNumber))
      : 1;
    const templates = existingSessions.filter((item) => item.weekNumber === templateWeek);

    const created: TrainingSession[] = [];
    for (let week = fromWeek; week <= toWeek; week += 1) {
      for (const tpl of templates) {
        const exists = existingSessions.some(
          (s) => s.weekNumber === week && s.dayOfWeek === tpl.dayOfWeek
        );
        if (exists) continue;
        const cloned: TrainingSession = {
          ...tpl,
          id: nextMockId("sess"),
          weekNumber: week,
          status: "DRAFT",
          exercises: tpl.exercises.map((ex) => ({ ...ex, id: nextMockId("presc") })),
          activityBlocks: (tpl.activityBlocks ?? []).map((b) => ({ ...b, id: nextMockId("blk") })),
        };
        mockDb.sessions.push(cloned);
        created.push(cloned);
      }
    }
    return HttpResponse.json(created, { status: 201 });
  }),

  http.get("/api/v1/training/trainings/periodization/:periodizationId", ({ params }) => {
    const list = mockDb.sessions.filter(
      (item) => item.periodizationId === params.periodizationId && !item.deleted
    );
    return HttpResponse.json(list);
  }),

  http.get("/api/v1/training/trainings/athlete/:athleteId", ({ params, request }) => {
    const url = new URL(request.url);
    const planId = url.searchParams.get("planId");
    const list = mockDb.sessions.filter(
      (item) =>
        item.athleteId === params.athleteId &&
        !item.deleted &&
        (!planId || item.planId === planId)
    );
    return HttpResponse.json(list);
  }),

  http.post("/api/v1/training/trainings", async ({ request }) => {
    const body = (await request.json()) as CreateSessionBody;
    const created: TrainingSession = {
      id: nextMockId("sess"),
      periodizationId: body.periodizationId,
      planId: body.planId,
      athleteId: body.athleteId,
      name: body.name,
      description: body.description || null,
      weekNumber: body.weekNumber,
      dayOfWeek: body.dayOfWeek,
      status: "DRAFT",
      exercises: [],
      deleted: false,
    };
    mockDb.sessions.push(created);
    return HttpResponse.json(created, { status: 201 });
  }),

  http.post("/api/v1/training/trainings/:sessionId/transition", async ({ params, request }) => {
    const body = (await request.json()) as TransitionBody;
    const session = mockDb.sessions.find((item) => item.id === params.sessionId && !item.deleted);
    if (!session) {
      return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
    }
    session.status = body.targetStatus;
    return HttpResponse.json(session);
  }),

  http.post("/api/v1/training/trainings/:sessionId/exercises", async ({ params, request }) => {
    const body = (await request.json()) as AddExercisePayload & {
      customExercise?: boolean;
      notes?: string | null;
    };
    const session = mockDb.sessions.find((item) => item.id === params.sessionId && !item.deleted);
    if (!session) {
      return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
    }

    const exercise = mockDb.exercises.find((item) => item.id === body.exerciseId);
    const prescription: ExercisePrescription = {
      id: nextMockId("presc"),
      exerciseId: body.exerciseId,
      exerciseName: body.exerciseName,
      customExercise: Boolean(body.customExercise),
      orderIndex: body.orderIndex ?? session.exercises.length + 1,
      sets: body.sets,
      repetitions: body.repetitions,
      repsMin: body.repsMin ?? null,
      repsMax: body.repsMax ?? null,
      tempo: body.tempo ?? null,
      technique: body.technique ?? null,
      load: body.load,
      intensityType: body.intensityType,
      intensityValue: body.intensityValue,
      restSeconds: body.restSeconds,
      notes: body.notes ?? null,
      exerciseVersion: exercise?.version ?? 1,
      newerVersionAvailable: Boolean(exercise?.superseded),
      currentExerciseId: null,
    };

    session.exercises.push(prescription);
    return HttpResponse.json(session, { status: 201 });
  }),

  http.put("/api/v1/training/trainings/:sessionId/exercises/reorder", async ({ params, request }) => {
    const body = (await request.json()) as ReorderBody;
    const session = mockDb.sessions.find((item) => item.id === params.sessionId && !item.deleted);
    if (!session) {
      return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
    }

    const orderMap = new Map<string, number>();
    body.orderedPrescriptionIds.forEach((id, index) => orderMap.set(id, index + 1));

    session.exercises = session.exercises
      .map((exercise) => ({
        ...exercise,
        orderIndex: orderMap.get(exercise.id) ?? exercise.orderIndex,
      }))
      .sort((a, b) => a.orderIndex - b.orderIndex);

    return HttpResponse.json(session);
  }),

  http.put(
    "/api/v1/training/trainings/:sessionId/exercises/:prescriptionId",
    async ({ params, request }) => {
      const body = (await request.json()) as UpdateExercisePrescriptionPayload;
      const session = mockDb.sessions.find(
        (item) => item.id === params.sessionId && !item.deleted
      );
      if (!session) {
        return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
      }

      const prescription = session.exercises.find(
        (item) => item.id === params.prescriptionId
      );
      if (!prescription) {
        return HttpResponse.json({ message: "Prescrição não encontrada." }, { status: 404 });
      }

      const targetExercise = body.exerciseId
        ? mockDb.exercises.find((item) => item.id === body.exerciseId)
        : undefined;

      prescription.exerciseId = body.exerciseId;
      prescription.exerciseName = body.exerciseName;
      prescription.sets = body.sets;
      prescription.repetitions = body.repetitions;
      prescription.repsMin = body.repsMin ?? null;
      prescription.repsMax = body.repsMax ?? null;
      prescription.tempo = body.tempo ?? null;
      prescription.technique = body.technique ?? null;
      prescription.load = body.load;
      prescription.intensityType = body.intensityType;
      prescription.intensityValue = body.intensityValue;
      prescription.restSeconds = body.restSeconds;
      prescription.notes = body.notes;
      if (targetExercise) {
        prescription.exerciseVersion = targetExercise.version;
        prescription.newerVersionAvailable = targetExercise.superseded;
        prescription.currentExerciseId = targetExercise.superseded
          ? prescription.currentExerciseId
          : null;
      }

      return HttpResponse.json(session);
    }
  ),

  http.post("/api/v1/training/trainings/:sessionId/activity-blocks", async ({ params, request }) => {
    const body = (await request.json()) as AddActivityBlockPayload & { durationSeconds?: number };
    const session = mockDb.sessions.find(
      (item) => item.id === params.sessionId && !item.deleted
    );
    if (!session) {
      return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
    }
    const block: ActivityBlock = {
      id: nextMockId("blk"),
      type: body.type,
      description: body.description,
      durationSeconds: body.durationSeconds ?? body.durationMinutes * 60,
      met: body.met ?? null,
      orderIndex: body.orderIndex ?? (session.activityBlocks?.length ?? 0),
    };
    session.activityBlocks = [...(session.activityBlocks ?? []), block];
    return HttpResponse.json(session, { status: 201 });
  }),

  http.delete(
    "/api/v1/training/trainings/:sessionId/activity-blocks/:blockId",
    ({ params }) => {
      const session = mockDb.sessions.find(
        (item) => item.id === params.sessionId && !item.deleted
      );
      if (!session) {
        return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
      }
      session.activityBlocks = (session.activityBlocks ?? []).filter(
        (b) => b.id !== params.blockId
      );
      return HttpResponse.json(session);
    }
  ),

  http.delete(
    "/api/v1/training/trainings/:sessionId/exercises/:prescriptionId",
    ({ params }) => {
      const session = mockDb.sessions.find(
        (item) => item.id === params.sessionId && !item.deleted
      );
      if (!session) {
        return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
      }

      session.exercises = session.exercises
        .filter((item) => item.id !== params.prescriptionId)
        .map((item, index) => ({ ...item, orderIndex: index + 1 }));

      return HttpResponse.json(session);
    }
  ),

  http.post("/api/v1/training/trainings/:sessionId/activity-blocks", async ({ params, request }) => {
    const body = (await request.json()) as AddActivityBlockPayload & { durationSeconds?: number };
    const session = mockDb.sessions.find(
      (item) => item.id === params.sessionId && !item.deleted
    );
    if (!session) {
      return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
    }
    const block: ActivityBlock = {
      id: nextMockId("blk"),
      type: body.type,
      description: body.description,
      durationSeconds: body.durationSeconds ?? body.durationMinutes * 60,
      met: body.met ?? null,
      orderIndex: body.orderIndex ?? (session.activityBlocks?.length ?? 0),
    };
    session.activityBlocks = [...(session.activityBlocks ?? []), block];
    return HttpResponse.json(session, { status: 201 });
  }),

  http.delete(
    "/api/v1/training/trainings/:sessionId/activity-blocks/:blockId",
    ({ params }) => {
      const session = mockDb.sessions.find(
        (item) => item.id === params.sessionId && !item.deleted
      );
      if (!session) {
        return HttpResponse.json({ message: "Sessão não encontrada." }, { status: 404 });
      }
      session.activityBlocks = (session.activityBlocks ?? []).filter(
        (b) => b.id !== params.blockId
      );
      return HttpResponse.json(session);
    }
  ),
];
