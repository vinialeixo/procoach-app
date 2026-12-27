import type { Assessment } from "./assessments";
import {
  CLASSIFICATION_LABEL,
  FOOD_STATE_LABEL,
  OBJECTIVE_LABEL,
  QUANTITY_UNIT_LABEL,
  STATUS_LABEL,
  buildShoppingList,
  type DietVersion,
  type EnergyBalance,
  type Meal,
} from "./diets";
import { formatInviteExpiration, inviteUrl } from "./invites";
import {
  formatIntensityLabel,
  formatRepsLabel,
  type Periodization,
  type TrainingPlan,
  type TrainingSession,
} from "./training";
import {
  BLOCK_TYPE_LABELS,
  DAY_LABELS,
  MICROCYCLE_LABELS,
  PLAN_STATUS_LABEL,
  TECHNIQUE_LABELS,
  formatDate,
} from "./training-labels";

/**
 * Formatadores puros e determinísticos de Resumo / Nota de Entrega para
 * WhatsApp (Issue #343).
 *
 * Invariantes:
 * - zero React, zero I/O, zero IA;
 * - zero dado clínico fabricado (campos ausentes são omitidos ou declarados);
 * - versões não aprovadas (`DRAFT` / `IN_REVIEW`) exibem aviso explícito;
 * - datas ISO `yyyy-mm-dd` são formatadas via `split("-")` (sem shift UTC).
 */

export type DietSummaryLevel = "executive" | "full" | "shopping-list";
export type TrainingSummaryLevel = "executive" | "full";
export type AssessmentSummaryLevel = "executive" | "full";

function formatNumber(value: number, maxDecimals = 1): string {
  return value.toLocaleString("pt-BR", { maximumFractionDigits: maxDecimals });
}

function formatSigned(value: number, suffix = "", maxDecimals = 1): string {
  const sign = value > 0 ? "+" : "";
  return `${sign}${formatNumber(value, maxDecimals)}${suffix}`;
}

/**
 * Formata data ISO `yyyy-mm-dd` sem `new Date()`, evitando deslocamento de dia
 * por fuso horário.
 */
function formatDateOnly(iso: string): string {
  const datePart = iso.slice(0, 10);
  const parts = datePart.split("-");
  if (parts.length !== 3) return iso;
  const [y, m, d] = parts;
  if (!y || !m || !d) return iso;
  return `${d}/${m}/${y}`;
}

function formatMealItemQuantity(
  item: Meal["items"][number]
): string {
  if (
    item.quantityUnit &&
    item.quantityUnit !== "GRAM" &&
    item.quantityValue != null
  ) {
    return `${formatNumber(item.quantityValue)} ${QUANTITY_UNIT_LABEL[item.quantityUnit]} (${formatNumber(item.quantityG)}g)`;
  }
  return `${formatNumber(item.quantityG)}g`;
}

function dietStatusNotice(diet: DietVersion): string | null {
  if (diet.status === "DRAFT") {
    return "ATENÇÃO: esta versão está em *Rascunho* e ainda não foi aprovada como protocolo vigente.";
  }
  if (diet.status === "IN_REVIEW") {
    return "ATENÇÃO: esta versão está *Em revisão* e ainda não foi aprovada como protocolo vigente.";
  }
  return null;
}

export type FormatDietSummaryParams = {
  diet: DietVersion;
  athleteName?: string;
  energyBalance?: EnergyBalance | null;
  level: DietSummaryLevel;
};

export function formatDietSummary({
  diet,
  athleteName,
  energyBalance,
  level,
}: FormatDietSummaryParams): string {
  const objective = OBJECTIVE_LABEL[diet.objective];
  const status = STATUS_LABEL[diet.status];
  const headerName = athleteName?.trim() ? ` — ${athleteName.trim()}` : "";
  const sortedMeals = [...(diet.meals ?? [])].sort((a, b) => a.order - b.order);
  const notice = dietStatusNotice(diet);

  if (level === "shopping-list") {
    const shoppingList = buildShoppingList(sortedMeals);
    const lines: string[] = [
      `*Lista de compras — Dieta v${diet.version}*${headerName}`,
      `Objetivo: ${objective} | Status: ${status}`,
      "Quantidades consolidadas *(por dia do plano)*.",
    ];
    if (notice) {
      lines.push("", notice);
    }

    if (shoppingList.foods.length === 0 && shoppingList.supplements.length === 0) {
      lines.push("", "Nenhum alimento cadastrado nas refeições desta versão.");
      return lines.join("\n");
    }

    if (shoppingList.foods.length > 0) {
      lines.push("", "*Alimentos (por dia do plano)*");
      for (const item of shoppingList.foods) {
        const stateLabel = FOOD_STATE_LABEL[item.state];
        const measures =
          item.householdMeasures.length > 0
            ? ` · ${item.householdMeasures.join(" / ")}`
            : "";
        lines.push(
          `• ${item.name} (${stateLabel}): ${formatNumber(item.totalQuantityG)} g${measures}`
        );
      }
    }

    if (shoppingList.supplements.length > 0) {
      lines.push("", "*Suplementos calóricos (por dia do plano)*");
      for (const item of shoppingList.supplements) {
        const stateLabel = FOOD_STATE_LABEL[item.state];
        const measures =
          item.householdMeasures.length > 0
            ? ` · ${item.householdMeasures.join(" / ")}`
            : "";
        lines.push(
          `• ${item.name} (${stateLabel}): ${formatNumber(item.totalQuantityG)} g${measures}`
        );
      }
    }

    lines.push("", "_ProCoach — Nota de entrega_");
    return lines.join("\n");
  }

  const lines: string[] = [
    `*Dieta v${diet.version}*${headerName}`,
    `Objetivo: ${objective} | Status: ${status}`,
  ];

  if (notice) {
    lines.push("", notice);
  }

  lines.push(
    "",
    "*Metas diárias*",
    `• Calorias: ${formatNumber(diet.macros.calories, 0)} kcal`,
    `• Proteínas: ${formatNumber(diet.macros.protein)} g`,
    `• Carboidratos: ${formatNumber(diet.macros.carbohydrates)} g`,
    `• Gorduras: ${formatNumber(diet.macros.fat)} g`
  );

  if (energyBalance) {
    const classLabel = CLASSIFICATION_LABEL[energyBalance.classification];
    lines.push(
      "",
      "*Balanço Energético*",
      `• GET estimado: ${formatNumber(energyBalance.getKcal, 0)} kcal`,
      `• Balanço: ${formatSigned(Math.round(energyBalance.balanceKcal), " kcal", 0)} (${classLabel}, ${formatSigned(energyBalance.balancePercent, "%")})`,
      `• Baseado na avaliação de ${formatDateOnly(energyBalance.basedOnAssessmentDate)}`
    );
  }

  if (diet.changeReason?.trim()) {
    lines.push("", `*Motivo da versão:* ${diet.changeReason.trim()}`);
  }

  if (level === "executive") {
    if (sortedMeals.length > 0) {
      lines.push("", `Refeições no plano: ${sortedMeals.length}`);
    }
    lines.push("", "_ProCoach — Resumo executivo_");
    return lines.join("\n");
  }

  // Nível "full"
  if (sortedMeals.length === 0) {
    lines.push("", "Nenhuma refeição detalhada nesta versão.");
  } else {
    lines.push("", `*Refeições (${sortedMeals.length})*`);
    for (const meal of sortedMeals) {
      const timePart = meal.time ? ` · ${meal.time}` : "";
      lines.push("", `*${meal.order}. ${meal.name}${timePart}*`);
      if (meal.notes?.trim()) {
        lines.push(`_${meal.notes.trim()}_`);
      }
      if (meal.items.length === 0) {
        lines.push("• Sem itens cadastrados");
      } else {
        for (const item of meal.items) {
          const stateLabel = FOOD_STATE_LABEL[item.state];
          const measure = item.householdMeasure?.trim()
            ? ` · ${item.householdMeasure.trim()}`
            : "";
          const prep = item.preparation?.trim()
            ? ` · Preparo: ${item.preparation.trim()}`
            : "";
          lines.push(
            `• ${item.name} — ${formatMealItemQuantity(item)} (${stateLabel})${measure}${prep}`
          );
        }
      }
    }
  }

  lines.push("", "_ProCoach — Nota de entrega completa_");
  return lines.join("\n");
}

function trainingStatusNotice(plan: TrainingPlan): string | null {
  if (plan.status === "DRAFT") {
    return "ATENÇÃO: este Plano de Treino está em *Rascunho* e ainda não foi publicado para o atleta.";
  }
  if (plan.status === "IN_REVIEW") {
    return "ATENÇÃO: este Plano de Treino está *Em revisão* e ainda não foi publicado para o atleta.";
  }
  return null;
}

export type FormatTrainingSummaryParams = {
  plan: TrainingPlan;
  periodization?: Periodization | null;
  sessions: TrainingSession[];
  athleteName?: string;
  weekNumber?: number | "all";
  level: TrainingSummaryLevel;
};

export function formatTrainingSummary({
  plan,
  periodization,
  sessions,
  athleteName,
  weekNumber = "all",
  level,
}: FormatTrainingSummaryParams): string {
  const statusLabel = PLAN_STATUS_LABEL[plan.status];
  const headerName = athleteName?.trim() ? ` — ${athleteName.trim()}` : "";
  const notice = trainingStatusNotice(plan);

  const activeSessions = sessions
    .filter((s) => !s.deleted)
    .filter((s) => (weekNumber === "all" ? true : s.weekNumber === weekNumber))
    .slice()
    .sort((a, b) => a.weekNumber - b.weekNumber || a.dayOfWeek - b.dayOfWeek);

  const periodRange =
    periodization && (periodization.startDate || periodization.endDate)
      ? `${formatDate(periodization.startDate)} — ${formatDate(periodization.endDate)}`
      : null;

  const lines: string[] = [
    `*Plano de Treino — ${plan.name} (v${plan.version})*${headerName}`,
    `Status: ${statusLabel}`,
  ];

  if (periodization) {
    lines.push(
      `Periodização: ${periodization.name}${periodRange ? ` (${periodRange})` : ""}`
    );
  }

  if (weekNumber !== "all") {
    const micro = periodization?.microcycles?.find((m) => m.weekNumber === weekNumber);
    const microSuffix = micro ? ` · Microciclo: ${MICROCYCLE_LABELS[micro.type]}` : "";
    lines.push(`Recorte: Semana ${weekNumber}${microSuffix}`);
  }

  if (notice) {
    lines.push("", notice);
  }

  if (plan.description?.trim()) {
    lines.push("", plan.description.trim());
  }

  if (activeSessions.length === 0) {
    lines.push("", "Nenhuma sessão cadastrada para este recorte.");
    lines.push("", "_ProCoach — Nota de entrega_");
    return lines.join("\n");
  }

  if (level === "executive") {
    lines.push("", `*Sessões (${activeSessions.length})*`);
    for (const session of activeSessions) {
      const dayLabel = DAY_LABELS[String(session.dayOfWeek)] ?? `Dia ${session.dayOfWeek}`;
      const exCount = session.exercises.length;
      const blocksCount = session.activityBlocks?.length ?? 0;
      const blocksText = blocksCount > 0 ? ` + ${blocksCount} bloco(s)` : "";
      lines.push(
        `• SEM ${session.weekNumber} · ${dayLabel}: ${session.name} (${exCount} exercício(s)${blocksText})`
      );
    }
    lines.push("", "_ProCoach — Resumo executivo_");
    return lines.join("\n");
  }

  // Nível "full"
  const byWeek = new Map<number, TrainingSession[]>();
  for (const session of activeSessions) {
    const bucket = byWeek.get(session.weekNumber) ?? [];
    bucket.push(session);
    byWeek.set(session.weekNumber, bucket);
  }

  for (const [week, weekSessions] of byWeek.entries()) {
    const micro = periodization?.microcycles?.find((m) => m.weekNumber === week);
    const microLabel = micro ? ` · ${MICROCYCLE_LABELS[micro.type]}` : "";
    lines.push("", `*Semana ${week}${microLabel}*`);

    for (const session of weekSessions) {
      const dayLabel = DAY_LABELS[String(session.dayOfWeek)] ?? `Dia ${session.dayOfWeek}`;
      lines.push("", `*${dayLabel} — ${session.name}*`);
      if (session.description?.trim()) {
        lines.push(`_${session.description.trim()}_`);
      }

      const ordered = session.exercises
        .slice()
        .sort((a, b) => a.orderIndex - b.orderIndex);
      if (ordered.length === 0) {
        lines.push("• Sem exercícios prescritos");
      } else {
        for (const ex of ordered) {
          const reps = formatRepsLabel(ex);
          const parts: string[] = [`${ex.sets}×${reps}`];

          if (ex.tempo?.trim()) {
            parts.push(`cadência ${ex.tempo.trim()}`);
          }

          if (ex.technique && ex.technique !== "STRAIGHT_SET") {
            parts.push(TECHNIQUE_LABELS[ex.technique] ?? ex.technique);
          }

          const intensityLabel = formatIntensityLabel(ex.intensityType, ex.intensityValue);
          if (ex.intensityType === "ABSOLUTE_LOAD") {
            // Evita duplicar a carga quando o tipo já é ABSOLUTE_LOAD.
            if (ex.intensityValue != null) {
              parts.push(intensityLabel ?? `${formatNumber(ex.intensityValue)} kg`);
            } else if (ex.load != null) {
              parts.push(`Carga absoluta ${formatNumber(ex.load)} kg`);
            } else {
              parts.push("Carga absoluta");
            }
          } else {
            if (ex.load != null) {
              parts.push(`${formatNumber(ex.load)} kg`);
            }
            if (intensityLabel) {
              parts.push(intensityLabel);
            }
          }

          parts.push(`desc. ${ex.restSeconds}s`);
          const notesSuffix = ex.notes?.trim() ? ` — ${ex.notes.trim()}` : "";
          lines.push(`• ${ex.exerciseName}: ${parts.join(" · ")}${notesSuffix}`);
        }
      }

      const blocks = (session.activityBlocks ?? [])
        .slice()
        .sort((a, b) => a.orderIndex - b.orderIndex);
      for (const block of blocks) {
        const typeLabel = BLOCK_TYPE_LABELS[block.type] ?? block.type;
        const minutes = Math.round(block.durationSeconds / 60);
        const metSuffix = block.met != null ? ` · MET ${formatNumber(block.met)}` : "";
        lines.push(
          `• [${typeLabel}] ${block.description} — ${minutes} min${metSuffix}`
        );
      }
    }
  }

  lines.push("", "_ProCoach — Nota de entrega completa_");
  return lines.join("\n");
}

export type FormatAssessmentComparisonParams = {
  assessments: Assessment[];
  athleteName?: string;
  level: AssessmentSummaryLevel;
};

type AssessmentMetricDef = {
  label: string;
  unit: string;
  deltaUnit: string;
  maxDecimals?: number;
  executive: boolean;
  get: (a: Assessment) => number | null;
};

const ASSESSMENT_METRICS: AssessmentMetricDef[] = [
  {
    label: "Peso",
    unit: " kg",
    deltaUnit: " kg",
    executive: true,
    get: (a) => a.measurements.weightKg,
  },
  {
    label: "% de gordura",
    unit: "%",
    deltaUnit: " pp",
    executive: true,
    get: (a) => a.measurements.bodyFatPercentage,
  },
  {
    label: "Massa muscular",
    unit: " kg",
    deltaUnit: " kg",
    executive: true,
    get: (a) => a.measurements.muscleMassKg,
  },
  {
    label: "Cintura",
    unit: " cm",
    deltaUnit: " cm",
    executive: true,
    get: (a) => a.measurements.waistCm,
  },
  {
    label: "Quadril",
    unit: " cm",
    deltaUnit: " cm",
    executive: false,
    get: (a) => a.measurements.hipCm,
  },
  {
    label: "Altura",
    unit: " cm",
    deltaUnit: " cm",
    executive: false,
    get: (a) => a.measurements.heightCm,
  },
  {
    label: "IMC",
    unit: "",
    deltaUnit: "",
    executive: true,
    get: (a) => a.metrics.imc,
  },
  {
    label: "TMB",
    unit: " kcal",
    deltaUnit: " kcal",
    maxDecimals: 0,
    executive: false,
    get: (a) => a.metrics.tmbKcal,
  },
  {
    label: "GET",
    unit: " kcal",
    deltaUnit: " kcal",
    maxDecimals: 0,
    executive: false,
    get: (a) => a.metrics.getKcal,
  },
];

export function formatAssessmentComparisonSummary({
  assessments,
  athleteName,
  level,
}: FormatAssessmentComparisonParams): string {
  const ordered = assessments
    .slice()
    .sort((a, b) => a.assessmentDate.localeCompare(b.assessmentDate));
  const headerName = athleteName?.trim() ? ` — ${athleteName.trim()}` : "";

  if (ordered.length === 0) {
    return `*Comparativo de Avaliações Físicas*${headerName}\nNenhuma avaliação selecionada.`;
  }

  const first = ordered[0];
  const last = ordered[ordered.length - 1];
  const periodLabel =
    ordered.length >= 2
      ? `${formatDateOnly(first.assessmentDate)} → ${formatDateOnly(last.assessmentDate)}`
      : formatDateOnly(first.assessmentDate);

  const lines: string[] = [
    `*Comparativo de Avaliações Físicas*${headerName}`,
    `Período: ${periodLabel} (${ordered.length} avaliação(ões))`,
  ];

  const metricsToShow =
    level === "executive"
      ? ASSESSMENT_METRICS.filter((m) => m.executive)
      : ASSESSMENT_METRICS;

  const metricLines: string[] = [];
  for (const metric of metricsToShow) {
    const values = ordered.map((a) => metric.get(a));
    if (values.every((v) => v == null)) continue;

    const decimals = metric.maxDecimals ?? 1;
    const formattedSeries = values
      .map((v) => (v == null ? "—" : `${formatNumber(v, decimals)}${metric.unit}`))
      .join(" → ");

    const firstVal = values[0];
    const lastVal = values[values.length - 1];
    const deltaPart =
      ordered.length >= 2 && firstVal != null && lastVal != null
        ? ` (${formatSigned(lastVal - firstVal, metric.deltaUnit, decimals)})`
        : "";

    metricLines.push(`• ${metric.label}: ${formattedSeries}${deltaPart}`);
  }

  if (metricLines.length > 0) {
    lines.push("", "*Evolução*", ...metricLines);
  } else {
    lines.push("", "Sem métricas numéricas comparáveis nas avaliações selecionadas.");
  }

  if (level === "full" && ordered.length >= 2) {
    lines.push(
      "",
      `Datas comparadas: ${ordered.map((a) => formatDateOnly(a.assessmentDate)).join(" | ")}`
    );
  }

  lines.push(
    "",
    level === "executive"
      ? "_ProCoach — Resumo executivo_"
      : "_ProCoach — Comparativo completo_"
  );
  return lines.join("\n");
}

export type FormatInviteNoteParams = {
  athleteName?: string;
  email: string;
  invitePath: string;
  expiresAt: string;
};

export function formatInviteNote({
  athleteName,
  email,
  invitePath,
  expiresAt,
}: FormatInviteNoteParams): string {
  const greetingName = athleteName?.trim() ? ` ${athleteName.trim()}` : "";
  const url = inviteUrl({ invitePath });
  const expiration = formatInviteExpiration(expiresAt);

  return [
    `Olá${greetingName}! Seu acesso ao *ProCoach* está pronto.`,
    "",
    `E-mail de acesso: ${email}`,
    `Link de convite (uso único): ${url}`,
    `Válido até: ${expiration}`,
    "",
    "Abra o link acima e defina sua senha para entrar. Se o link expirar, me avise que gero um novo.",
  ].join("\n");
}
