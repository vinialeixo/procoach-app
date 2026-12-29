import type { Assessment } from "./assessments";
import {
  CLASSIFICATION_LABEL,
  OBJECTIVE_LABEL,
  STATUS_LABEL,
  computeDerivedMacros,
  type DietVersion,
  type EnergyBalance,
} from "./diets";
import type { Periodization, TrainingPlan, TrainingSession } from "./training";
import {
  DAY_LABELS,
  MICROCYCLE_LABELS,
  PLAN_STATUS_LABEL,
  formatDate,
} from "./training-labels";

/**
 * Gerador puro e determinístico de Card Visual PNG 4:5 (1080×1350) no estilo
 * "Dossiê de Federação" (Pavilion Navy `#0f1b2d` + glow terracota `#c84b22` /
 * emerald `#157347`), pronto para envio junto com a mensagem no WhatsApp.
 *
 * Invariantes:
 * - zero dados inventados (tudo deriva das props reais);
 * - todo texto interpolado no SVG passa por `escapeXml`;
 * - `buildShareCardSvg` é puro e testável em Node/jsdom;
 * - `renderShareCardPng` usa `<canvas>` 1080×1350 e falha de forma previsível
 *   quando o ambiente não suporta rasterização (ex.: jsdom).
 */

export const SHARE_CARD_WIDTH = 1080;
export const SHARE_CARD_HEIGHT = 1350;

export type ShareCardDietData = {
  kind: "diet";
  diet: DietVersion;
  athleteName?: string;
  energyBalance?: EnergyBalance | null;
  deltaKcal?: number | null;
};

export type ShareCardTrainingData = {
  kind: "training";
  plan: TrainingPlan;
  periodization?: Periodization | null;
  sessions: TrainingSession[];
  athleteName?: string;
  weekNumber?: number | "all";
};

export type ShareCardAssessmentData = {
  kind: "assessment";
  assessments: Assessment[];
  athleteName?: string;
};

export type ShareCardData =
  | ShareCardDietData
  | ShareCardTrainingData
  | ShareCardAssessmentData;

export function escapeXml(value: string): string {
  return value
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

function truncate(value: string, maxLen: number): string {
  const clean = value.trim().replace(/\s+/g, " ");
  if (clean.length <= maxLen) return clean;
  return `${clean.slice(0, maxLen - 1)}…`;
}

function formatNumber(value: number, maxDecimals = 1): string {
  return value.toLocaleString("pt-BR", { maximumFractionDigits: maxDecimals });
}

function formatSigned(value: number, suffix = "", maxDecimals = 1): string {
  const sign = value > 0 ? "+" : "";
  return `${sign}${formatNumber(value, maxDecimals)}${suffix}`;
}

function formatDateOnly(iso: string): string {
  const parts = iso.slice(0, 10).split("-");
  if (parts.length !== 3) return iso;
  return `${parts[2]}/${parts[1]}/${parts[0]}`;
}

function cardShell(params: {
  eyebrow: string;
  versionPill: string;
  athleteName?: string;
  headline: string;
  statusBadge: string;
  statusColor: string;
  statusBg: string;
  accentGlow: string;
  bodySvg: string;
  footerNote?: string;
}): string {
  const nameText = truncate(params.athleteName?.trim() || "Atleta", 36);
  const headlineText = truncate(params.headline, 38);
  const footerText = truncate(
    params.footerNote?.trim() || "Protocolo acompanhado no ProCoach",
    68
  );

  return `<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="${SHARE_CARD_WIDTH}" height="${SHARE_CARD_HEIGHT}" viewBox="0 0 ${SHARE_CARD_WIDTH} ${SHARE_CARD_HEIGHT}">
  <defs>
    <linearGradient id="bgGrad" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="#0b1422"/>
      <stop offset="55%" stop-color="#0f1b2d"/>
      <stop offset="100%" stop-color="#142338"/>
    </linearGradient>
    <radialGradient id="glowTop" cx="88%" cy="10%" r="52%">
      <stop offset="0%" stop-color="${params.accentGlow}" stop-opacity="0.30"/>
      <stop offset="100%" stop-color="${params.accentGlow}" stop-opacity="0"/>
    </radialGradient>
    <radialGradient id="glowBottom" cx="12%" cy="92%" r="48%">
      <stop offset="0%" stop-color="#157347" stop-opacity="0.22"/>
      <stop offset="100%" stop-color="#157347" stop-opacity="0"/>
    </radialGradient>
  </defs>

  <!-- Base Pavilion Navy -->
  <rect width="${SHARE_CARD_WIDTH}" height="${SHARE_CARD_HEIGHT}" fill="url(#bgGrad)"/>
  <rect width="${SHARE_CARD_WIDTH}" height="${SHARE_CARD_HEIGHT}" fill="url(#glowTop)"/>
  <rect width="${SHARE_CARD_WIDTH}" height="${SHARE_CARD_HEIGHT}" fill="url(#glowBottom)"/>

  <!-- Moldura editorial sutil -->
  <rect x="44" y="44" width="992" height="1262" rx="32" fill="none" stroke="#283b56" stroke-width="2"/>

  <!-- Header: BrandMark 01 + Version Pill -->
  <g transform="translate(88, 92)">
    <rect x="0" y="0" width="68" height="68" rx="16" fill="#172740" stroke="#283b56" stroke-width="2"/>
    <g transform="translate(10, 10) scale(0.5)">
      <path d="M28 72V34c0-7.7 6.3-14 14-14h11c11.6 0 21 8.8 21 20s-9.4 20-21 20H39" stroke="#f4f6f9" stroke-width="11" stroke-linecap="round" stroke-linejoin="round" fill="none"/>
      <circle cx="53" cy="40" r="7.5" fill="#c84b22"/>
    </g>
    <text x="88" y="34" fill="#f4f6f9" font-family="Instrument Sans, Inter, system-ui, sans-serif" font-size="28" font-weight="700" letter-spacing="-0.5">ProCoach</text>
    <text x="88" y="58" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="18" font-weight="500" letter-spacing="1.8">${escapeXml(params.eyebrow.toUpperCase())}</text>
  </g>

  <g transform="translate(992, 100)">
    <rect x="-188" y="0" width="188" height="48" rx="24" fill="#172740" stroke="#c84b22" stroke-opacity="0.55" stroke-width="2"/>
    <text x="-94" y="32" text-anchor="middle" fill="#f09574" font-family="JetBrains Mono, ui-monospace, monospace" font-size="22" font-weight="600">${escapeXml(params.versionPill)}</text>
  </g>

  <!-- Linha divisória -->
  <line x1="88" y1="202" x2="992" y2="202" stroke="#283b56" stroke-width="1.5"/>

  <!-- Atleta + Título + Status -->
  <text x="88" y="274" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="24" font-weight="500">${escapeXml(nameText)}</text>
  <text x="88" y="334" fill="#f4f6f9" font-family="Instrument Sans, Inter, system-ui, sans-serif" font-size="52" font-weight="700" letter-spacing="-1.2">${escapeXml(headlineText)}</text>

  <g transform="translate(88, 368)">
    <rect x="0" y="0" width="210" height="44" rx="22" fill="${params.statusBg}" stroke="${params.statusColor}" stroke-opacity="0.5" stroke-width="1.5"/>
    <text x="105" y="29" text-anchor="middle" fill="${params.statusColor}" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="600">${escapeXml(params.statusBadge)}</text>
  </g>

  <!-- Corpo específico do domínio -->
  ${params.bodySvg}

  <!-- Rodapé -->
  <line x1="88" y1="1178" x2="992" y2="1178" stroke="#283b56" stroke-width="1.5"/>
  <text x="88" y="1226" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="22" font-weight="400">${escapeXml(footerText)}</text>
  <text x="88" y="1264" fill="#f09574" font-family="JetBrains Mono, ui-monospace, monospace" font-size="20" font-weight="600">procoach.app</text>
  <text x="992" y="1264" text-anchor="end" fill="#6f84a0" font-family="Inter, system-ui, sans-serif" font-size="18" font-weight="500">Dossiê de Entrega</text>
</svg>`;
}

function buildDietCardSvg(data: ShareCardDietData): string {
  const { diet, athleteName, energyBalance, deltaKcal } = data;
  const derived = computeDerivedMacros(diet.macros, energyBalance?.weightKg ?? null);
  const pPct = Math.max(0, Math.min(100, derived.proteinPct));
  const cPct = Math.max(0, Math.min(100 - pPct, derived.carbsPct));
  const fPct = Math.max(0, 100 - pPct - cPct);

  const barWidth = 904;
  const pW = Math.round((barWidth * pPct) / 100);
  const cW = Math.round((barWidth * cPct) / 100);
  const fW = Math.max(0, barWidth - pW - cW);

  const isWarningStatus = diet.status === "DRAFT" || diet.status === "IN_REVIEW";
  const statusColor = isWarningStatus ? "#f6c473" : diet.status === "APPROVED" ? "#7ed9ab" : "#a6b7ce";
  const statusBg = isWarningStatus ? "#2a2211" : diet.status === "APPROVED" ? "#11291f" : "#172740";

  const deltaLabel =
    deltaKcal != null && deltaKcal !== 0
      ? `${formatSigned(Math.round(deltaKcal), " kcal", 0)} vs. anterior`
      : energyBalance
        ? `${formatSigned(Math.round(energyBalance.balanceKcal), " kcal", 0)} · ${CLASSIFICATION_LABEL[energyBalance.classification]}`
        : `${diet.meals.length} refeição(ões)`;

  const balanceLine = energyBalance
    ? `GET ${formatNumber(energyBalance.getKcal, 0)} kcal · Base ${formatDateOnly(energyBalance.basedOnAssessmentDate)}`
    : `${OBJECTIVE_LABEL[diet.objective]} · Meta prescrita`;

  const bodySvg = `
  <!-- KPI principal -->
  <g transform="translate(88, 456)">
    <rect x="0" y="0" width="904" height="236" rx="24" fill="#172740" stroke="#283b56" stroke-width="1.5"/>
    <text x="48" y="62" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="22" font-weight="500" letter-spacing="1.4">META DIÁRIA</text>
    <text x="48" y="156" fill="#f4f6f9" font-family="JetBrains Mono, ui-monospace, monospace" font-size="88" font-weight="700" letter-spacing="-2">${escapeXml(formatNumber(diet.macros.calories, 0))}</text>
    <text x="48" y="200" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="24" font-weight="500">${escapeXml(`kcal / dia · ${balanceLine}`)}</text>
    <g transform="translate(856, 54)">
      <rect x="-270" y="0" width="270" height="46" rx="23" fill="#0b1422" stroke="#283b56" stroke-width="1.5"/>
      <text x="-135" y="30" text-anchor="middle" fill="#f09574" font-family="JetBrains Mono, ui-monospace, monospace" font-size="19" font-weight="600">${escapeXml(truncate(deltaLabel, 24))}</text>
    </g>
  </g>

  <!-- Grid 3 colunas: Proteínas / Carboidratos / Gorduras -->
  <g transform="translate(88, 732)">
    <rect x="0" y="0" width="286" height="214" rx="20" fill="#172740" stroke="#283b56" stroke-width="1.5"/>
    <rect x="0" y="0" width="286" height="8" rx="4" fill="#c84b22"/>
    <text x="32" y="54" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="600">PROTEÍNAS</text>
    <text x="32" y="132" fill="#f4f6f9" font-family="JetBrains Mono, ui-monospace, monospace" font-size="56" font-weight="700">${escapeXml(`${formatNumber(diet.macros.protein)}g`)}</text>
    <text x="32" y="178" fill="#f09574" font-family="JetBrains Mono, ui-monospace, monospace" font-size="22" font-weight="500">${escapeXml(`${formatNumber(pPct, 0)}% kcal`)}</text>

    <rect x="309" y="0" width="286" height="214" rx="20" fill="#172740" stroke="#283b56" stroke-width="1.5"/>
    <rect x="309" y="0" width="286" height="8" rx="4" fill="#157347"/>
    <text x="341" y="54" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="600">CARBOIDRATOS</text>
    <text x="341" y="132" fill="#f4f6f9" font-family="JetBrains Mono, ui-monospace, monospace" font-size="56" font-weight="700">${escapeXml(`${formatNumber(diet.macros.carbohydrates)}g`)}</text>
    <text x="341" y="178" fill="#7ed9ab" font-family="JetBrains Mono, ui-monospace, monospace" font-size="22" font-weight="500">${escapeXml(`${formatNumber(cPct, 0)}% kcal`)}</text>

    <rect x="618" y="0" width="286" height="214" rx="20" fill="#172740" stroke="#283b56" stroke-width="1.5"/>
    <rect x="618" y="0" width="286" height="8" rx="4" fill="#d9942a"/>
    <text x="650" y="54" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="600">GORDURAS</text>
    <text x="650" y="132" fill="#f4f6f9" font-family="JetBrains Mono, ui-monospace, monospace" font-size="56" font-weight="700">${escapeXml(`${formatNumber(diet.macros.fat)}g`)}</text>
    <text x="650" y="178" fill="#f6c473" font-family="JetBrains Mono, ui-monospace, monospace" font-size="22" font-weight="500">${escapeXml(`${formatNumber(fPct, 0)}% kcal`)}</text>
  </g>

  <!-- Barra proporcional 3 segmentos -->
  <g transform="translate(88, 992)">
    <text x="0" y="28" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="600" letter-spacing="1.2">DISTRIBUIÇÃO CALÓRICA</text>
    <clipPath id="macroBarClip">
      <rect x="0" y="52" width="${barWidth}" height="34" rx="17"/>
    </clipPath>
    <g clip-path="url(#macroBarClip)">
      <rect x="0" y="52" width="${pW}" height="34" fill="#c84b22"/>
      <rect x="${pW}" y="52" width="${cW}" height="34" fill="#157347"/>
      <rect x="${pW + cW}" y="52" width="${fW}" height="34" fill="#d9942a"/>
    </g>
    <text x="0" y="122" fill="#f4f6f9" font-family="Inter, system-ui, sans-serif" font-size="22" font-weight="500">${escapeXml(`P ${formatNumber(pPct, 0)}%  ·  C ${formatNumber(cPct, 0)}%  ·  G ${formatNumber(fPct, 0)}%`)}</text>
  </g>
  `;

  return cardShell({
    eyebrow: "Plano Alimentar",
    versionPill: `DIETA v${diet.version}`,
    athleteName,
    headline: OBJECTIVE_LABEL[diet.objective],
    statusBadge: STATUS_LABEL[diet.status],
    statusColor,
    statusBg,
    accentGlow: "#c84b22",
    bodySvg,
    footerNote: diet.changeReason
      ? `Motivo: ${diet.changeReason}`
      : isWarningStatus
        ? "Versão não aprovada — uso apenas para revisão."
        : "Versão prescrita pelo coach no ProCoach.",
  });
}

function buildTrainingCardSvg(data: ShareCardTrainingData): string {
  const { plan, periodization, sessions, athleteName, weekNumber = "all" } = data;
  const filtered = sessions
    .filter((s) => !s.deleted)
    .filter((s) => (weekNumber === "all" ? true : s.weekNumber === weekNumber))
    .slice()
    .sort((a, b) => a.weekNumber - b.weekNumber || a.dayOfWeek - b.dayOfWeek);

  const isWarningStatus = plan.status === "DRAFT" || plan.status === "IN_REVIEW";
  const statusColor = isWarningStatus ? "#f6c473" : plan.status === "ACTIVE" ? "#7ed9ab" : "#a6b7ce";
  const statusBg = isWarningStatus ? "#2a2211" : plan.status === "ACTIVE" ? "#11291f" : "#172740";

  const micro =
    weekNumber !== "all"
      ? periodization?.microcycles?.find((m) => m.weekNumber === weekNumber)
      : undefined;

  const periodLine = periodization
    ? `${truncate(periodization.name, 34)}${
        periodization.startDate || periodization.endDate
          ? ` · ${formatDate(periodization.startDate)}–${formatDate(periodization.endDate)}`
          : ""
      }`
    : "Plano de Treino versionado";

  const totalExercises = filtered.reduce((acc, s) => acc + s.exercises.length, 0);
  const preview = filtered.slice(0, 5);
  const extraCount = Math.max(0, filtered.length - preview.length);

  const sessionRows = preview
    .map((s, idx) => {
      const y = 78 + idx * 82;
      const dayLabel = DAY_LABELS[String(s.dayOfWeek)] ?? `Dia ${s.dayOfWeek}`;
      return `
      <g transform="translate(0, ${y})">
        <rect x="0" y="0" width="904" height="68" rx="14" fill="#172740" stroke="#283b56" stroke-width="1.5"/>
        <text x="28" y="42" fill="#f09574" font-family="JetBrains Mono, ui-monospace, monospace" font-size="20" font-weight="600">${escapeXml(`S${s.weekNumber}`)}</text>
        <text x="92" y="42" fill="#f4f6f9" font-family="Inter, system-ui, sans-serif" font-size="24" font-weight="600">${escapeXml(truncate(s.name, 34))}</text>
        <text x="876" y="42" text-anchor="end" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="500">${escapeXml(`${dayLabel} · ${s.exercises.length} ex.`)}</text>
      </g>`;
    })
    .join("");

  const bodySvg = `
  <g transform="translate(88, 456)">
    <rect x="0" y="0" width="438" height="168" rx="22" fill="#172740" stroke="#283b56" stroke-width="1.5"/>
    <text x="36" y="54" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="600" letter-spacing="1.2">${escapeXml(weekNumber === "all" ? "SESSÕES NO PLANO" : `SESSÕES · SEMANA ${weekNumber}`)}</text>
    <text x="36" y="128" fill="#f4f6f9" font-family="JetBrains Mono, ui-monospace, monospace" font-size="64" font-weight="700">${escapeXml(String(filtered.length))}</text>

    <rect x="466" y="0" width="438" height="168" rx="22" fill="#172740" stroke="#283b56" stroke-width="1.5"/>
    <text x="502" y="54" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="600" letter-spacing="1.2">EXERCÍCIOS</text>
    <text x="502" y="128" fill="#f4f6f9" font-family="JetBrains Mono, ui-monospace, monospace" font-size="64" font-weight="700">${escapeXml(String(totalExercises))}</text>
  </g>

  <g transform="translate(88, 654)">
    <text x="0" y="34" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="22" font-weight="600" letter-spacing="1.2">${escapeXml(
      micro ? `CRONOGRAMA · ${MICROCYCLE_LABELS[micro.type].toUpperCase()}` : "CRONOGRAMA DE SESSÕES"
    )}</text>
    ${
      preview.length > 0
        ? sessionRows
        : `<text x="0" y="112" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="24">Nenhuma sessão cadastrada para este recorte.</text>`
    }
    ${
      extraCount > 0
        ? `<text x="0" y="${78 + preview.length * 82 + 30}" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20">+ ${extraCount} sessão(ões) no resumo em texto</text>`
        : ""
    }
  </g>
  `;

  return cardShell({
    eyebrow: "Plano de Treino",
    versionPill: `TREINO v${plan.version}`,
    athleteName,
    headline: plan.name,
    statusBadge: PLAN_STATUS_LABEL[plan.status],
    statusColor,
    statusBg,
    accentGlow: "#c84b22",
    bodySvg,
    footerNote: periodLine,
  });
}

function buildAssessmentCardSvg(data: ShareCardAssessmentData): string {
  const ordered = data.assessments
    .slice()
    .sort((a, b) => a.assessmentDate.localeCompare(b.assessmentDate));
  const first = ordered[0];
  const last = ordered[ordered.length - 1];

  const periodLabel =
    first && last && ordered.length >= 2
      ? `${formatDateOnly(first.assessmentDate)} → ${formatDateOnly(last.assessmentDate)}`
      : first
        ? formatDateOnly(first.assessmentDate)
        : "Sem datas";

  type CardMetric = {
    label: string;
    valueText: string;
    deltaText: string;
    accent: string;
  };

  const candidates: (CardMetric | null)[] = first && last
    ? [
        {
          label: "PESO",
          valueText: `${formatNumber(last.measurements.weightKg)} kg`,
          deltaText: formatSigned(last.measurements.weightKg - first.measurements.weightKg, " kg"),
          accent: "#c84b22",
        },
        last.measurements.bodyFatPercentage != null
          ? {
              label: "% GORDURA",
              valueText: `${formatNumber(last.measurements.bodyFatPercentage)}%`,
              deltaText:
                first.measurements.bodyFatPercentage != null
                  ? formatSigned(
                      last.measurements.bodyFatPercentage - first.measurements.bodyFatPercentage,
                      " pp"
                    )
                  : "—",
              accent: "#157347",
            }
          : null,
        last.measurements.muscleMassKg != null
          ? {
              label: "MASSA MUSCULAR",
              valueText: `${formatNumber(last.measurements.muscleMassKg)} kg`,
              deltaText:
                first.measurements.muscleMassKg != null
                  ? formatSigned(last.measurements.muscleMassKg - first.measurements.muscleMassKg, " kg")
                  : "—",
              accent: "#7ed9ab",
            }
          : null,
        last.measurements.waistCm != null
          ? {
              label: "CINTURA",
              valueText: `${formatNumber(last.measurements.waistCm)} cm`,
              deltaText:
                first.measurements.waistCm != null
                  ? formatSigned(last.measurements.waistCm - first.measurements.waistCm, " cm")
                  : "—",
              accent: "#f6c473",
            }
          : null,
      ]
    : [];

  const metrics = candidates.filter((m): m is CardMetric => m !== null).slice(0, 4);

  const tiles = metrics
    .map((m, idx) => {
      const col = idx % 2;
      const row = Math.floor(idx / 2);
      const x = col * 466;
      const y = row * 244;
      return `
      <g transform="translate(${x}, ${y})">
        <rect x="0" y="0" width="438" height="214" rx="22" fill="#172740" stroke="#283b56" stroke-width="1.5"/>
        <rect x="0" y="0" width="438" height="8" rx="4" fill="${m.accent}"/>
        <text x="36" y="56" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="20" font-weight="600" letter-spacing="1.2">${escapeXml(m.label)}</text>
        <text x="36" y="132" fill="#f4f6f9" font-family="JetBrains Mono, ui-monospace, monospace" font-size="52" font-weight="700">${escapeXml(m.valueText)}</text>
        <text x="36" y="180" fill="${m.accent}" font-family="JetBrains Mono, ui-monospace, monospace" font-size="24" font-weight="600">${escapeXml(`Δ ${m.deltaText}`)}</text>
      </g>`;
    })
    .join("");

  const bodySvg = `
  <g transform="translate(88, 466)">
    <text x="0" y="28" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="22" font-weight="600" letter-spacing="1.2">EVOLUÇÃO REAL (${ordered.length} AVALIAÇÕES)</text>
    <g transform="translate(0, 56)">
      ${
        metrics.length > 0
          ? tiles
          : `<text x="0" y="64" fill="#a6b7ce" font-family="Inter, system-ui, sans-serif" font-size="24">Sem métricas registradas para exibição.</text>`
      }
    </g>
  </g>
  `;

  return cardShell({
    eyebrow: "Avaliação Física",
    versionPill: `${ordered.length} AVAL.`,
    athleteName: data.athleteName,
    headline: "Comparativo",
    statusBadge: periodLabel,
    statusColor: "#7ed9ab",
    statusBg: "#11291f",
    accentGlow: "#157347",
    bodySvg,
    footerNote: `Período analisado: ${periodLabel}`,
  });
}

/**
 * Gera o SVG puro (1080×1350, proporção 4:5) para qualquer domínio suportado.
 */
export function buildShareCardSvg(data: ShareCardData): string {
  switch (data.kind) {
    case "diet":
      return buildDietCardSvg(data);
    case "training":
      return buildTrainingCardSvg(data);
    case "assessment":
      return buildAssessmentCardSvg(data);
  }
}

/**
 * Nome de arquivo sugerido para download/compartilhamento do card PNG.
 */
export function getShareCardFilename(data: ShareCardData): string {
  switch (data.kind) {
    case "diet":
      return `procoach-dieta-v${data.diet.version}.png`;
    case "training":
      return `procoach-treino-v${data.plan.version}.png`;
    case "assessment":
      return `procoach-comparativo-avaliacoes.png`;
  }
}

/**
 * Converte o SVG 1080×1350 em um `Blob` PNG via `<canvas>`.
 * Rejeita com erro descritivo em ambientes sem suporte a Canvas 2D / `toBlob`.
 */
export async function renderShareCardPng(data: ShareCardData): Promise<Blob> {
  if (typeof document === "undefined" || typeof Image === "undefined") {
    throw new Error("Renderização de imagem indisponível neste ambiente.");
  }

  const svg = buildShareCardSvg(data);
  const svgBlob = new Blob([svg], { type: "image/svg+xml;charset=utf-8" });
  const url = URL.createObjectURL(svgBlob);

  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const image = new Image();
      image.onload = () => resolve(image);
      image.onerror = () => reject(new Error("Não foi possível carregar o template do card."));
      image.src = url;
    });

    const canvas = document.createElement("canvas");
    canvas.width = SHARE_CARD_WIDTH;
    canvas.height = SHARE_CARD_HEIGHT;
    const ctx = canvas.getContext("2d");
    if (!ctx) {
      throw new Error("Contexto 2D indisponível para gerar o PNG.");
    }
    ctx.drawImage(img, 0, 0, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT);

    return await new Promise<Blob>((resolve, reject) => {
      if (typeof canvas.toBlob !== "function") {
        reject(new Error("Exportação PNG (toBlob) indisponível neste navegador."));
        return;
      }
      canvas.toBlob((blob) => {
        if (blob) resolve(blob);
        else reject(new Error("Falha ao gerar o arquivo PNG do card."));
      }, "image/png");
    });
  } finally {
    URL.revokeObjectURL(url);
  }
}
