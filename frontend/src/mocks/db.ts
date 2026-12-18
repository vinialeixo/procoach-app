import type {
  AthleteStatus,
  Goal,
  PendingInviteSummary,
  Sex,
} from "@/lib/athletes";
import type { AthleteInvite } from "@/lib/invites";
import type { AssessmentMetrics } from "@/lib/assessments";
import type { ApiDiet, FoodCatalogItem } from "@/lib/diets";
import type {
  Exercise,
  Periodization,
  TrainingPlan,
  TrainingSession,
} from "@/lib/training";
import type {
  AthleteNotification,
  DevicePlatform,
  NotificationPreferences,
} from "@/lib/notifications";
import type { AdminAccount, CoachAccessStatus, CoachStatus } from "@/lib/admin";
import { extractBearerPayload } from "./jwt";

export type MockCoach = {
  id: string;
  name: string;
  email: string;
  status: CoachStatus;
  accessStatus: CoachAccessStatus;
  createdAt: string;
  inviteExpiresAt?: string | null;
  /** Senha apenas no mock em memória; nunca é devolvida pela API. */
  password?: string | null;
};

export type MockApiAthlete = {
  id: string;
  coachId: string;
  name: string;
  email: string | null;
  sex: Sex;
  birthDate: string;
  height: number;
  weight: number;
  goal: Goal;
  status: AthleteStatus;
  createdAt: string;
  hasCredential: boolean;
  pendingInvite: PendingInviteSummary | null;
};

export type MockInviteRecord = AthleteInvite & {
  token: string;
};

export type MockAdminAccount = AdminAccount & {
  /** Senha apenas no mock em memória; nunca é devolvida pela API. */
  password: string;
  /** Timestamp (ms) da última troca/reset de senha para invalidar refresh tokens antigos. */
  passwordChangedAt: number | null;
};

export type MockCoachInvite = {
  token: string;
  coachId: string;
  coachName: string;
  email: string;
  expiresAt: string;
  status: "PENDING" | "ACCEPTED" | "REVOKED";
};

export type MockApiAssessment = {
  id: string;
  athleteId: string;
  assessmentDate: string;
  weightKg: number;
  heightCm: number;
  bodyFatPercentage: number | null;
  muscleMassKg: number | null;
  waistCm: number | null;
  hipCm: number | null;
  bmrEquation?: "HARRIS_BENEDICT" | "MIFFLIN_ST_JEOR" | "KATCH_MCARDLE";
  activityFactor?: number;
  createdAt: string;
  metrics: AssessmentMetrics;
};

export type MockDeviceRecord = {
  athleteId: string;
  token: string;
  platform: DevicePlatform;
};

export type MockDbState = {
  coaches: MockCoach[];
  currentCoachId: string;
  adminAccounts: MockAdminAccount[];
  coachInvites: MockCoachInvite[];
  athletes: MockApiAthlete[];
  invites: MockInviteRecord[];
  assessments: MockApiAssessment[];
  diets: ApiDiet[];
  foods: FoodCatalogItem[];
  exercises: Exercise[];
  periodizations: Periodization[];
  plans: TrainingPlan[];
  sessions: TrainingSession[];
  notifications: Record<string, AthleteNotification[]>;
  notificationPreferences: Record<string, NotificationPreferences>;
  devices: MockDeviceRecord[];
};

export const MOCK_ADMIN_CREDENTIALS = {
  id: "00000000-0000-4000-8000-000000000001",
  username: "admin",
  email: "admin@procoach.local",
  name: "Administrador ProCoach",
};

export const MOCK_COACH_CREDENTIALS = {
  id: "11111111-1111-4111-8111-111111111111",
  name: "Vinícius Coach",
  email: "coach@procoach.app",
};

export const MOCK_PENDING_COACH_ID = "11111111-1111-4111-8111-111111111112";
export const MOCK_SUSPENDED_COACH_ID = "11111111-1111-4111-8111-111111111113";
export const MOCK_ARCHIVED_COACH_ID = "11111111-1111-4111-8111-111111111114";

export const MOCK_ATHLETE_CREDENTIALS = {
  athleteId: "22222222-2222-4222-8222-222222222201",
  name: "Lucas Silva",
  email: "lucas@procoach.app",
};

let idCounter = 100;

export function nextMockId(prefix = "mock"): string {
  idCounter += 1;
  return `${prefix}-${idCounter.toString().padStart(4, "0")}`;
}

function createInitialState(): MockDbState {
  const coachId = MOCK_COACH_CREDENTIALS.id;
  const lucasId = MOCK_ATHLETE_CREDENTIALS.athleteId;
  const marianaId = "22222222-2222-4222-8222-222222222202";
  const rafaelId = "22222222-2222-4222-8222-222222222203";
  const camilaId = "22222222-2222-4222-8222-222222222204";
  const diegoId = "22222222-2222-4222-8222-222222222205";
  const fernandaId = "22222222-2222-4222-8222-222222222206";

  const futureExpiry = new Date(Date.now() + 5 * 24 * 60 * 60 * 1000).toISOString();
  const pendingCoachInviteExpiry = new Date(
    Date.now() + 6 * 60 * 60 * 1000
  ).toISOString();

  return {
    currentCoachId: coachId,
    coaches: [
      {
        id: MOCK_COACH_CREDENTIALS.id,
        name: MOCK_COACH_CREDENTIALS.name,
        email: MOCK_COACH_CREDENTIALS.email,
        status: "ACTIVE",
        accessStatus: "ACTIVE",
        createdAt: "2026-01-10T12:00:00Z",
        inviteExpiresAt: null,
        password: null,
      },
      {
        id: MOCK_PENDING_COACH_ID,
        name: "Maria Fernanda de Albuquerque Vasconcelos",
        email: "maria.albuquerque@alta-performance.com.br",
        status: "ACTIVE",
        accessStatus: "INVITE_PENDING",
        createdAt: "2026-11-25T09:30:00Z",
        inviteExpiresAt: pendingCoachInviteExpiry,
        password: null,
      },
      {
        id: MOCK_SUSPENDED_COACH_ID,
        name: "Bruno Henrique Cavalcanti",
        email: "bruno.cavalcanti@tracklab.io",
        status: "SUSPENDED",
        accessStatus: "DISABLED",
        createdAt: "2026-06-03T14:00:00Z",
        inviteExpiresAt: null,
        password: null,
      },
      {
        id: MOCK_ARCHIVED_COACH_ID,
        name: "Eduardo Silveira Rocha",
        email: "eduardo.rocha@legado-esporte.com",
        status: "CANCELLED",
        accessStatus: "DISABLED",
        createdAt: "2025-02-14T10:00:00Z",
        inviteExpiresAt: null,
        password: null,
      },
    ],
    adminAccounts: [
      {
        id: MOCK_ADMIN_CREDENTIALS.id,
        username: MOCK_ADMIN_CREDENTIALS.username,
        email: MOCK_ADMIN_CREDENTIALS.email,
        enabled: true,
        mustChangePassword: false,
        createdAt: "2026-01-01T09:00:00Z",
        password: "procoach",
        passwordChangedAt: null,
      },
      {
        id: "00000000-0000-4000-8000-000000000002",
        username: "beatriz.admin",
        email: "beatriz.admin@procoach.local",
        enabled: true,
        mustChangePassword: true,
        createdAt: "2026-11-20T10:15:00Z",
        password: "senha-inicial",
        passwordChangedAt: null,
      },
    ],
    coachInvites: [
      {
        token: "mock-coach-invite-maria",
        coachId: MOCK_PENDING_COACH_ID,
        coachName: "Maria Fernanda de Albuquerque Vasconcelos",
        email: "maria.albuquerque@alta-performance.com.br",
        expiresAt: pendingCoachInviteExpiry,
        status: "PENDING",
      },
    ],
    athletes: [
      {
        id: lucasId,
        coachId,
        name: "Lucas Silva",
        email: "lucas@procoach.app",
        sex: "MALE",
        birthDate: "1995-04-12",
        height: 178,
        weight: 82.5,
        goal: "HYPERTROPHY",
        status: "ACTIVE",
        createdAt: "2026-08-01T10:00:00.000Z",
        hasCredential: true,
        pendingInvite: null,
      },
      {
        id: marianaId,
        coachId,
        name: "Mariana Costa",
        email: "mariana@procoach.app",
        sex: "FEMALE",
        birthDate: "1998-09-23",
        height: 165,
        weight: 63.0,
        goal: "CUTTING",
        status: "ACTIVE",
        createdAt: "2026-09-10T14:30:00.000Z",
        hasCredential: false,
        pendingInvite: {
          id: "inv-mariana-1",
          email: "mariana@procoach.app",
          expiresAt: futureExpiry,
        },
      },
      {
        id: rafaelId,
        coachId,
        name: "Rafael Mendes",
        email: "rafael@procoach.app",
        sex: "MALE",
        birthDate: "1991-01-15",
        height: 182,
        weight: 90.0,
        goal: "RECOMPOSITION",
        status: "PAUSED",
        createdAt: "2026-07-15T09:00:00.000Z",
        hasCredential: false,
        pendingInvite: null,
      },
      {
        id: camilaId,
        coachId: MOCK_SUSPENDED_COACH_ID,
        name: "Camila Andrade",
        email: "camila.andrade@tracklab.io",
        sex: "FEMALE",
        birthDate: "1996-03-19",
        height: 168,
        weight: 61.5,
        goal: "HYPERTROPHY",
        status: "ACTIVE",
        createdAt: "2026-06-15T11:00:00.000Z",
        hasCredential: true,
        pendingInvite: null,
      },
      {
        id: diegoId,
        coachId: MOCK_SUSPENDED_COACH_ID,
        name: "Diego Ferreira",
        email: "diego.ferreira@tracklab.io",
        sex: "MALE",
        birthDate: "1990-11-02",
        height: 180,
        weight: 86.0,
        goal: "CUTTING",
        status: "PAUSED",
        createdAt: "2026-07-02T16:20:00.000Z",
        hasCredential: false,
        pendingInvite: null,
      },
      {
        id: fernandaId,
        coachId: MOCK_ARCHIVED_COACH_ID,
        name: "Fernanda Lima",
        email: "fernanda.lima@legado-esporte.com",
        sex: "FEMALE",
        birthDate: "1993-08-08",
        height: 162,
        weight: 58.0,
        goal: "MAINTENANCE",
        status: "FINISHED",
        createdAt: "2025-03-01T10:00:00.000Z",
        hasCredential: false,
        pendingInvite: null,
      },
    ],
    invites: [
      {
        id: "inv-mariana-1",
        athleteId: marianaId,
        email: "mariana@procoach.app",
        expiresAt: futureExpiry,
        createdAt: "2026-11-10T12:00:00.000Z",
        status: "PENDING",
        token: "mock-invite-mariana",
      },
    ],
    assessments: [
      {
        id: "assess-lucas-1",
        athleteId: lucasId,
        assessmentDate: "2026-09-01",
        weightKg: 80.0,
        heightCm: 178,
        bodyFatPercentage: 15.2,
        muscleMassKg: 38.4,
        waistCm: 83.0,
        hipCm: 99.0,
        createdAt: "2026-09-01T11:00:00.000Z",
        metrics: {
          imc: 25.25,
          tmbKcal: 1768,
          getKcal: 2122,
          weightChangeKg: null,
          weightChangePercent: null,
        },
      },
      {
        id: "assess-lucas-2",
        athleteId: lucasId,
        assessmentDate: "2026-10-15",
        weightKg: 82.5,
        heightCm: 178,
        bodyFatPercentage: 14.5,
        muscleMassKg: 40.1,
        waistCm: 82.0,
        hipCm: 100.0,
        createdAt: "2026-10-15T11:00:00.000Z",
        metrics: {
          imc: 26.04,
          tmbKcal: 1793,
          getKcal: 2152,
          weightChangeKg: 2.5,
          weightChangePercent: 3.13,
        },
      },
    ],
    diets: [
      {
        id: "diet-lucas-v1",
        coachId,
        athleteId: lucasId,
        objective: "HYPERTROPHY",
        calories: 2700,
        protein: 185,
        carbohydrates: 330,
        fat: 70,
        status: "ARCHIVED",
        version: 1,
        previousVersionId: null,
        changeReason: null,
        createdAt: "2026-09-02T10:00:00.000Z",
        updatedAt: "2026-10-16T09:00:00.000Z",
        readOnly: true,
        deleted: false,
        createdBy: coachId,
        updatedBy: coachId,
        meals: [
          {
            id: "meal-v1-1",
            name: "Café da manhã",
            order: 1,
            time: "07:30",
            notes: null,
            target: { calories: 500, protein: 30, carbohydrates: 45, fat: 22 },
            items: [
              {
                id: "item-v1-1",
                foodId: null,
                name: "Ovos mexidos",
                source: "TACO",
                kind: "FOOD",
                state: "AS_SERVED",
                quantityG: 150,
                householdMeasure: "3 unidades",
                preparation: "Mexidos sem óleo",
                calories: 210,
                protein: 18,
                carbohydrates: 2,
                fat: 15,
              },
            ],
            totals: { calories: 210, protein: 18, carbohydrates: 2, fat: 15 },
          },
        ],
        totals: { calories: 210, protein: 18, carbohydrates: 2, fat: 15 },
      },
      {
        id: "diet-lucas-v2",
        coachId,
        athleteId: lucasId,
        objective: "HYPERTROPHY",
        calories: 2950,
        protein: 200,
        carbohydrates: 375,
        fat: 72,
        status: "APPROVED",
        version: 2,
        previousVersionId: "diet-lucas-v1",
        changeReason: "Ajuste calórico após ganho de massa magra na avaliação de outubro",
        createdAt: "2026-10-16T09:15:00.000Z",
        updatedAt: "2026-10-16T09:30:00.000Z",
        readOnly: false,
        deleted: false,
        createdBy: coachId,
        updatedBy: coachId,
        meals: [
          {
            id: "meal-1",
            name: "Café da manhã",
            order: 1,
            time: "07:30",
            notes: "Tomar 500 ml de água ao acordar",
            target: { calories: 550, protein: 35, carbohydrates: 50, fat: 24 },
            items: [
              {
                id: "item-1",
                foodId: null,
                name: "Ovos mexidos",
                source: "TACO",
                kind: "FOOD",
                state: "AS_SERVED",
                quantityG: 200,
                quantityUnit: "UNIT",
                quantityValue: 4,
                householdMeasure: "4 unidades",
                preparation: "Mexidos na frigideira antiaderente",
                foodGroup: "Ovos e derivados",
                calories: 280,
                protein: 24,
                carbohydrates: 2,
                fat: 20,
              },
              {
                id: "item-2",
                foodId: null,
                name: "Aveia em flocos",
                source: "TACO",
                kind: "FOOD",
                state: "RAW",
                quantityG: 60,
                quantityUnit: "TABLESPOON",
                quantityValue: 4,
                householdMeasure: "4 colheres de sopa",
                preparation: null,
                foodGroup: "Cereais e derivados",
                calories: 230,
                protein: 8,
                carbohydrates: 40,
                fat: 4,
              },
            ],
            totals: { calories: 510, protein: 32, carbohydrates: 42, fat: 24 },
          },
          {
            id: "meal-2",
            name: "Almoço",
            order: 2,
            time: "12:30",
            notes: null,
            target: { calories: 650, protein: 60, carbohydrates: 75, fat: 10 },
            items: [
              {
                id: "item-3",
                foodId: null,
                name: "Peito de frango grelhado",
                source: "TACO",
                kind: "FOOD",
                state: "AS_SERVED",
                quantityG: 180,
                householdMeasure: "1 filé grande",
                preparation: "Grelhado",
                calories: 295,
                protein: 55,
                carbohydrates: 0,
                fat: 6,
              },
              {
                id: "item-4",
                foodId: null,
                name: "Arroz branco cozido",
                source: "TACO",
                kind: "FOOD",
                state: "AS_SERVED",
                quantityG: 250,
                householdMeasure: "10 colheres de sopa",
                preparation: null,
                calories: 320,
                protein: 6,
                carbohydrates: 70,
                fat: 1,
              },
            ],
            totals: { calories: 615, protein: 61, carbohydrates: 70, fat: 7 },
          },
          {
            id: "meal-3",
            name: "Pós-treino",
            order: 3,
            time: "18:00",
            notes: "Consumir até 30 min após o treino",
            target: null,
            items: [
              {
                id: "item-5",
                foodId: null,
                name: "Whey Protein Concentrado",
                source: "CUSTOM",
                kind: "SUPPLEMENT_CALORIC",
                state: "RAW",
                quantityG: 30,
                householdMeasure: "1 scoop",
                preparation: "Diluído em 250 ml de água",
                calories: 120,
                protein: 24,
                carbohydrates: 3,
                fat: 1.5,
              },
            ],
            totals: { calories: 120, protein: 24, carbohydrates: 3, fat: 1.5 },
          },
        ],
        totals: { calories: 1245, protein: 117, carbohydrates: 115, fat: 32.5 },
      },
      {
        id: "diet-mariana-v1",
        coachId,
        athleteId: marianaId,
        objective: "CUTTING",
        calories: 1750,
        protein: 140,
        carbohydrates: 170,
        fat: 55,
        status: "DRAFT",
        version: 1,
        previousVersionId: null,
        changeReason: null,
        createdAt: "2026-11-01T15:00:00.000Z",
        updatedAt: "2026-11-01T15:00:00.000Z",
        readOnly: false,
        deleted: false,
        createdBy: coachId,
        updatedBy: coachId,
        meals: [],
        totals: { calories: 1750, protein: 140, carbohydrates: 170, fat: 55 },
      },
    ],
    exercises: [
      {
        id: "ex-bench-v1",
        name: "Supino Reto com Barra (v1)",
        muscleGroups: ["PEITO", "TRICEPS", "OMBROS"],
        equipment: "Barra e Banco Reto",
        execution: "Desça a barra controladamente até tocar a linha média do peitoral.",
        commonErrors: ["Abrir excessivamente os cotovelos"],
        progressions: ["Supino com pausa"],
        regressions: ["Supino com halteres"],
        contraindications: ["Dor aguda no ombro"],
        references: [
          {
            authors: "Schoenfeld BJ",
            title: "Biomechanics of Chest Training",
            source: "Strength & Conditioning Journal",
            year: 2020,
          },
        ],
        version: 1,
        superseded: true,
      },
      {
        id: "ex-bench-v2",
        name: "Supino Reto com Barra",
        muscleGroups: ["PEITO", "TRICEPS", "OMBROS"],
        equipment: "Barra e Banco Reto",
        execution: "Mantenha escápulas retraídas e desça a barra até o esterno.",
        commonErrors: ["Tirar o quadril do banco", "Abrir cotovelos a 90 graus"],
        progressions: ["Supino com pausa de 2s"],
        regressions: ["Flexão de braços"],
        contraindications: ["Lesão aguda de manguito rotador"],
        references: [
          {
            authors: "Schoenfeld BJ",
            title: "Resistance Training Mechanics",
            source: "JSCR",
            year: 2022,
          },
        ],
        version: 2,
        superseded: false,
      },
      {
        id: "ex-squat",
        name: "Agachamento Livre",
        muscleGroups: ["QUADRICEPS", "GLUTEOS", "LOMBAR"],
        equipment: "Barra e Rack",
        execution: "Agache mantendo o tronco firme e joelhos alinhados aos pés.",
        commonErrors: ["Valgo dinâmico", "Perda de curvatura lombar"],
        progressions: ["Agachamento com pausa"],
        regressions: ["Goblet Squat"],
        contraindications: ["Dor lombar aguda"],
        references: [],
        version: 1,
        superseded: false,
      },
      {
        id: "ex-pulldown",
        name: "Puxada Frontal Aberta",
        muscleGroups: ["COSTAS", "BICEPS"],
        equipment: "Polia Alta",
        execution: "Puxe a barra em direção à parte superior do peito mantendo peito aberto.",
        commonErrors: ["Balançar o tronco para trás"],
        progressions: ["Barra fixa pronada"],
        regressions: ["Puxada com elástico"],
        contraindications: [],
        references: [],
        version: 1,
        superseded: false,
      },
      {
        id: "ex-rdl",
        name: "Levantamento Terra Romeno",
        muscleGroups: ["POSTERIOR_DE_COXA", "GLUTEOS", "LOMBAR"],
        equipment: "Barra",
        execution: "Empurre o quadril para trás mantendo a barra rente às pernas.",
        commonErrors: ["Flexionar a coluna lombar"],
        progressions: ["RDL unilateral"],
        regressions: ["Ponte de glúteos"],
        contraindications: ["Hérnia discal sintomática"],
        references: [],
        version: 1,
        superseded: false,
      },
      {
        id: "ex-ohp",
        name: "Desenvolvimento com Halteres",
        muscleGroups: ["OMBROS", "TRICEPS"],
        equipment: "Halteres e Banco",
        execution: "Empurre os halteres acima da cabeça sem hiperestender a lombar.",
        commonErrors: ["Arquear excessivamente as costas"],
        progressions: ["Desenvolvimento em pé com barra"],
        regressions: ["Elevação lateral"],
        contraindications: ["Impacto subacromial agudo"],
        references: [],
        version: 1,
        superseded: false,
      },
    ],
    periodizations: [
      {
        id: "per-lucas-1",
        athleteId: lucasId,
        name: "Mesociclo Hipertrofia Q4",
        description: "Bloco de 8 semanas com foco em progressão de carga.",
        startDate: "2026-10-01",
        endDate: "2026-11-26",
        status: "ACTIVE",
        totalWeeks: 8,
        microcycles: [
          { weekNumber: 1, type: "BASE", notes: "Adaptação técnica" },
          { weekNumber: 2, type: "BASE", notes: null },
          { weekNumber: 3, type: "SHOCK", notes: "Progressão de séries" },
          { weekNumber: 4, type: "DELOAD", notes: "Redução de 40% no volume" },
        ],
        weeklySplits: [
          { dayOfWeek: 1, label: "Treino A — Superiores", muscleGroups: ["PEITO", "OMBROS", "TRICEPS"], restDay: false },
          { dayOfWeek: 2, label: "Treino B — Inferiores", muscleGroups: ["QUADRICEPS", "POSTERIOR_DE_COXA", "PANTURRILHA"], restDay: false },
          { dayOfWeek: 3, label: "Descanso / Cardio leve", muscleGroups: ["CARDIO"], restDay: true },
          { dayOfWeek: 4, label: "Treino C — Costas e Bíceps", muscleGroups: ["COSTAS", "BICEPS", "ABDOMEN"], restDay: false },
        ],
        deleted: false,
      },
    ],
    plans: [
      {
        id: "plan-lucas-v1",
        athleteId: lucasId,
        periodizationId: "per-lucas-1",
        name: "Upper / Lower Base",
        description: "Versão inicial de adaptação.",
        version: 1,
        previousVersionId: null,
        status: "FINISHED",
        createdAt: "2026-10-01T09:00:00.000Z",
        updatedAt: "2026-10-20T09:00:00.000Z",
        deleted: false,
      },
      {
        id: "plan-lucas-v2",
        athleteId: lucasId,
        periodizationId: "per-lucas-1",
        name: "Upper / Lower Progressão",
        description: "Aumento de volume em peito e posteriores.",
        version: 2,
        previousVersionId: "plan-lucas-v1",
        status: "ACTIVE",
        createdAt: "2026-10-21T10:00:00.000Z",
        updatedAt: "2026-10-21T10:30:00.000Z",
        deleted: false,
      },
    ],
    sessions: [
      {
        id: "sess-lucas-a",
        periodizationId: "per-lucas-1",
        planId: "plan-lucas-v2",
        athleteId: lucasId,
        name: "Treino A — Superiores (Empurrar)",
        description: "Foco em peitoral e ombros",
        weekNumber: 1,
        dayOfWeek: 1,
        status: "ACTIVE",
        deleted: false,
        exercises: [
          {
            id: "presc-1",
            exerciseId: "ex-bench-v1",
            exerciseName: "Supino Reto com Barra (v1)",
            customExercise: false,
            orderIndex: 1,
            sets: 4,
            repetitions: 8,
            load: 80,
            intensityType: "RPE",
            intensityValue: 8,
            restSeconds: 120,
            notes: "Controlar excêntrica em 2s",
            exerciseVersion: 1,
            newerVersionAvailable: true,
            currentExerciseId: "ex-bench-v2",
          },
          {
            id: "presc-2",
            exerciseId: "ex-ohp",
            exerciseName: "Desenvolvimento com Halteres",
            customExercise: false,
            orderIndex: 2,
            sets: 3,
            repetitions: 10,
            load: 22,
            intensityType: "RIR",
            intensityValue: 2,
            restSeconds: 90,
            notes: null,
            exerciseVersion: 1,
            newerVersionAvailable: false,
            currentExerciseId: null,
          },
        ],
      },
      {
        id: "sess-lucas-b",
        periodizationId: "per-lucas-1",
        planId: "plan-lucas-v2",
        athleteId: lucasId,
        name: "Treino B — Inferiores",
        description: "Foco em quadríceps e posteriores",
        weekNumber: 1,
        dayOfWeek: 3,
        status: "ACTIVE",
        deleted: false,
        exercises: [
          {
            id: "presc-3",
            exerciseId: "ex-squat",
            exerciseName: "Agachamento Livre",
            customExercise: false,
            orderIndex: 1,
            sets: 4,
            repetitions: 6,
            load: 110,
            intensityType: "RPE",
            intensityValue: 8.5,
            restSeconds: 150,
            notes: null,
            exerciseVersion: 1,
            newerVersionAvailable: false,
            currentExerciseId: null,
          },
          {
            id: "presc-4",
            exerciseId: "ex-rdl",
            exerciseName: "Levantamento Terra Romeno",
            customExercise: false,
            orderIndex: 2,
            sets: 3,
            repetitions: 10,
            load: 90,
            intensityType: "RIR",
            intensityValue: 2,
            restSeconds: 120,
            notes: null,
            exerciseVersion: 1,
            newerVersionAvailable: false,
            currentExerciseId: null,
          },
        ],
      },
    ],
    notifications: {
      [lucasId]: [
        {
          id: "notif-1",
          type: "DIET_APPROVED",
          message: "Sua dieta v2 (Hipertrofia · 2.950 kcal) foi aprovada pelo coach.",
          referenceType: "DIET",
          referenceId: "diet-lucas-v2",
          createdAt: "2026-10-16T09:35:00.000Z",
          read: false,
          readAt: null,
        },
        {
          id: "notif-2",
          type: "TRAINING_PLAN_ACTIVE",
          message: "Novo plano de treino 'Upper / Lower Progressão' liberado.",
          referenceType: "TRAINING_PLAN",
          referenceId: "plan-lucas-v2",
          createdAt: "2026-10-21T10:35:00.000Z",
          read: false,
          readAt: null,
        },
        {
          id: "notif-3",
          type: "ASSESSMENT_CREATED",
          message: "Nova avaliação física registrada em 15/10/2026.",
          referenceType: "ASSESSMENT",
          referenceId: "assess-lucas-2",
          createdAt: "2026-10-15T11:05:00.000Z",
          read: true,
          readAt: "2026-10-15T12:00:00.000Z",
        },
      ],
    },
    notificationPreferences: {
      [lucasId]: { emailEnabled: true, pushEnabled: false },
    },
    devices: [],
    foods: [
      {
        id: "food-taco-frango",
        tacoId: "taco:frango-peito-sem-pele-cru",
        name: "Peito de frango, sem pele, cru",
        category: "Carnes e derivados",
        macrosPer100g: { calories: 119, protein: 21.5, carbohydrates: 0, fat: 3.0 },
        ediblePortionPercent: 100,
        householdMeasure: "1 filé médio",
        householdMeasureGrams: 100,
        source: "TACO",
        stateDefault: "RAW",
        coachId: null,
        coachApproved: false,
      },
      {
        id: "food-taco-arroz",
        tacoId: "taco:arroz-tipo-1-cru",
        name: "Arroz branco, tipo 1, cru",
        category: "Cereais e derivados",
        macrosPer100g: { calories: 358, protein: 7.2, carbohydrates: 78.8, fat: 0.3 },
        ediblePortionPercent: 100,
        householdMeasure: "3 colheres de servir",
        householdMeasureGrams: 100,
        source: "TACO",
        stateDefault: "RAW",
        coachId: null,
        coachApproved: false,
      },
      {
        id: "food-taco-aveia",
        tacoId: "taco:aveia-flocos-crua",
        name: "Aveia, flocos, crua",
        category: "Cereais e derivados",
        macrosPer100g: { calories: 394, protein: 13.9, carbohydrates: 66.6, fat: 8.5 },
        ediblePortionPercent: 100,
        householdMeasure: "2 colheres de sopa",
        householdMeasureGrams: 30,
        source: "TACO",
        stateDefault: "RAW",
        coachId: null,
        coachApproved: false,
      },
      {
        id: "food-custom-whey",
        tacoId: null,
        name: "Whey Protein Concentrado",
        category: "Suplementos",
        macrosPer100g: { calories: 400, protein: 80, carbohydrates: 10, fat: 5 },
        ediblePortionPercent: 100,
        householdMeasure: "1 scoop",
        householdMeasureGrams: 30,
        source: "CUSTOM",
        stateDefault: "AS_SERVED",
        coachId: MOCK_COACH_CREDENTIALS.id,
        coachApproved: true,
      },
    ],
  };
}

export let mockDb: MockDbState = createInitialState();

export function resetMockDb(): MockDbState {
  idCounter = 100;
  mockDb = createInitialState();
  return mockDb;
}

/**
 * Resolve o coachId efetivo de uma requisição mockada: usa `sub` do JWT quando
 * autenticado como COACH, ou cai no `mockDb.currentCoachId` para testes sem header.
 */
export function resolveMockCoachId(request?: Request): string {
  const payload = request ? extractBearerPayload(request) : null;
  if (payload?.role === "COACH" && payload.sub) {
    return payload.sub;
  }
  return mockDb.currentCoachId;
}

export function findMockCoach(coachId: string): MockCoach {
  return (
    mockDb.coaches.find((c) => c.id === coachId) ??
    mockDb.coaches[0]
  );
}
