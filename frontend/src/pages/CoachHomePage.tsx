import { Link } from "react-router-dom";
import { AppShell } from "@/layouts/AppShell";
import { ButtonLink } from "@/components/ui/ButtonLink";
import { Icon, type IconName } from "@/components/ui/Icon";
import { Skeleton } from "@/components/ui/Skeleton";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { StateMessage } from "@/components/ui/StateMessage";
import {
  Athlete,
  GOAL_LABEL,
  getAthleteAccessStatus,
  useAthletes,
} from "@/lib/athletes";
import { useAnimatedNumber } from "@/lib/useAnimatedNumber";
import { COACH_NAV } from "@/lib/coach-nav";
import "./HomeCards.css";

const SHORTCUTS: {
  to: string;
  title: string;
  text: string;
  icon: IconName;
}[] = [
  {
    to: "/coach/athletes",
    title: "Atletas",
    text: "Veja a carteira, abra fichas, avaliações e dietas.",
    icon: "users",
  },
  {
    to: "/coach/athletes/new",
    title: "Novo atleta",
    text: "Cadastre um atleta e convide-o para o app.",
    icon: "user-plus",
  },
  {
    to: "/coach/training",
    title: "Treinos e biblioteca",
    text: "Monte planos, sessões e prescrições.",
    icon: "dumbbell",
  },
];

type AttentionItem = {
  athlete: Athlete;
  kind: "INVITE_EXPIRING" | "INVITE_PENDING" | "NO_ACCESS";
  label: string;
  cta: string;
};

function getInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "?";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

function buildAttentionInbox(activeAthletes: Athlete[]): {
  items: AttentionItem[];
  totalCount: number;
} {
  const now = Date.now();
  const fortyEightHoursMs = 48 * 60 * 60 * 1000;
  const items: AttentionItem[] = [];

  for (const athlete of activeAthletes) {
    const access = getAthleteAccessStatus(athlete);
    if (access === "INVITE_PENDING" && athlete.pendingInvite) {
      const expiresAtMs = Date.parse(athlete.pendingInvite.expiresAt);
      const remainingMs = Number.isNaN(expiresAtMs) ? Infinity : expiresAtMs - now;
      if (remainingMs <= 0) {
        items.push({
          athlete,
          kind: "INVITE_EXPIRING",
          label: "Convite expirado",
          cta: "Reenviar convite",
        });
      } else if (remainingMs <= fortyEightHoursMs) {
        const hours = Math.max(1, Math.round(remainingMs / (60 * 60 * 1000)));
        items.push({
          athlete,
          kind: "INVITE_EXPIRING",
          label: `Convite expira em ${hours}h`,
          cta: "Gerenciar convite",
        });
      } else {
        items.push({
          athlete,
          kind: "INVITE_PENDING",
          label: "Convite aguardando aceite",
          cta: "Ver convite",
        });
      }
    } else if (access === "NO_ACCESS") {
      items.push({
        athlete,
        kind: "NO_ACCESS",
        label: "Sem acesso ao app",
        cta: "Convidar",
      });
    }
  }

  return { items: items.slice(0, 6), totalCount: items.length };
}

export function CoachHomePage() {
  const { data: athletes, isLoading, isError, refetch } = useAthletes();

  const allAthletes = athletes ?? [];
  const activeAthletes = allAthletes.filter((a) => a.status === "ACTIVE");
  const pausedOrFinished = allAthletes.filter((a) => a.status !== "ACTIVE");
  const recentAthletes = activeAthletes.slice(0, 5);
  const { items: attentionItems, totalCount: totalAttentionCount } =
    buildAttentionInbox(activeAthletes);

  const animatedActiveCount = useAnimatedNumber(isLoading ? 0 : activeAthletes.length);
  const animatedAttentionCount = useAnimatedNumber(isLoading ? 0 : totalAttentionCount);
  const animatedPausedCount = useAnimatedNumber(isLoading ? 0 : pausedOrFinished.length);

  return (
    <AppShell navItems={COACH_NAV}>
      <header className="coach-home__header">
        <div>
          <h1>Painel do coach</h1>
          <p>Pulso da carteira, pendências de acesso e atalhos de trabalho.</p>
        </div>
        <ButtonLink to="/coach/athletes/new" className="coach-home__primary-cta">
          <Icon name="user-plus" size={17} />
          Novo atleta
        </ButtonLink>
      </header>

      <section className="coach-home__anchor" aria-label="Pulso clínico">
        <div className="coach-home__anchor-head">
          <span className="coach-home__anchor-title">Resumo da carteira</span>
          <Link to="/coach/athletes" className="coach-home__anchor-link">
            Abrir carteira
            <Icon name="arrow-right" size={14} />
          </Link>
        </div>
        <div className="coach-home__pulse">
          <div className="coach-home__kpi">
            <span className="coach-home__kpi-label">Atletas ativos</span>
            {isLoading ? (
              <Skeleton variant="dark" width={56} height={36} />
            ) : (
              <strong className="coach-home__kpi-value coach-home__kpi-value--emerald">
                {animatedActiveCount}
              </strong>
            )}
            <span className="coach-home__kpi-meta">Em acompanhamento corrente</span>
          </div>
          <div className="coach-home__kpi coach-home__kpi--warn">
            <span className="coach-home__kpi-label">Atenção pendente</span>
            {isLoading ? (
              <Skeleton variant="dark" width={56} height={36} />
            ) : (
              <strong
                className={`coach-home__kpi-value ${
                  totalAttentionCount > 0 ? "coach-home__kpi-value--accent" : ""
                }`}
              >
                {animatedAttentionCount}
              </strong>
            )}
            <span className="coach-home__kpi-meta">Convites e acessos em aberto</span>
          </div>
          <div className="coach-home__kpi">
            <span className="coach-home__kpi-label">Pausados / finalizados</span>
            {isLoading ? (
              <Skeleton variant="dark" width={56} height={36} />
            ) : (
              <strong className="coach-home__kpi-value">{animatedPausedCount}</strong>
            )}
            <span className="coach-home__kpi-meta">Histórico preservado</span>
          </div>
        </div>
      </section>

      {isError ? (
        <StateMessage
          kind="error"
          title="Não foi possível carregar o resumo da carteira"
          description="Verifique a conexão e tente atualizar."
          onRetry={() => refetch()}
        />
      ) : isLoading ? (
        <div className="coach-home__workspace" role="status" aria-busy="true">
          <span className="sr-only">Carregando resumo da carteira…</span>
          <section className="coach-home__panel" aria-hidden="true">
            <Skeleton width={160} height={20} />
            <div className="coach-home__skeleton-stack">
              <Skeleton height={44} />
              <Skeleton height={44} />
              <Skeleton height={44} />
            </div>
          </section>
          <section className="coach-home__panel" aria-hidden="true">
            <Skeleton width={180} height={20} />
            <div className="coach-home__skeleton-stack">
              <Skeleton height={44} />
              <Skeleton height={44} />
              <Skeleton height={44} />
            </div>
          </section>
        </div>
      ) : (
        <div
          className={
            attentionItems.length > 0 && recentAthletes.length > 0
              ? "coach-home__workspace"
              : "coach-home__workspace coach-home__workspace--single"
          }
        >
          {attentionItems.length > 0 && (
            <section className="coach-home__panel" aria-label="Inbox de atenção">
              <div className="coach-home__panel-head">
                <h2>
                  Inbox de atenção
                  {totalAttentionCount > attentionItems.length && (
                    <span className="coach-home__count-note">
                      {" "}
                      ({attentionItems.length} de {totalAttentionCount})
                    </span>
                  )}
                </h2>
                <Link to="/coach/athletes" className="coach-home__see-all">
                  Gerenciar carteira
                </Link>
              </div>
              <ul className="coach-home__athlete-list">
                {attentionItems.map(({ athlete, kind, label, cta }) => (
                  <li key={athlete.id}>
                    <Link
                      to={`/coach/athletes/${athlete.id}`}
                      className="coach-home__inbox-row"
                    >
                      <span
                        className={`coach-home__inbox-icon coach-home__inbox-icon--${
                          kind === "INVITE_EXPIRING" ? "warn" : "neutral"
                        }`}
                      >
                        <Icon
                          name={kind === "INVITE_EXPIRING" ? "alert-triangle" : "clock"}
                          size={15}
                        />
                      </span>
                      <span className="coach-home__inbox-body">
                        <span className="coach-home__athlete-name">{athlete.name}</span>
                        <span
                          className={`coach-home__inbox-tag coach-home__inbox-tag--${
                            kind === "INVITE_EXPIRING" ? "warn" : "neutral"
                          }`}
                        >
                          {label}
                        </span>
                      </span>
                      <span className="coach-home__inbox-cta">
                        {cta}
                        <Icon name="chevron-right" size={14} />
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {recentAthletes.length > 0 && (
            <section className="coach-home__panel" aria-label="Acesso rápido a atletas">
              <div className="coach-home__panel-head">
                <h2>Acesso rápido — atletas ativos</h2>
                <Link to="/coach/athletes" className="coach-home__see-all">
                  Ver todos
                </Link>
              </div>
              <ul className="coach-home__athlete-list">
                {recentAthletes.map((athlete) => (
                  <li key={athlete.id}>
                    <Link
                      to={`/coach/athletes/${athlete.id}`}
                      className="coach-home__athlete-row"
                    >
                      <span className="coach-home__avatar" aria-hidden="true">
                        {getInitials(athlete.name)}
                      </span>
                      <span className="coach-home__athlete-info">
                        <span className="coach-home__athlete-name">{athlete.name}</span>
                        <span className="coach-home__athlete-goal">
                          {GOAL_LABEL[athlete.goal] ?? athlete.goal ?? "Sem objetivo registrado"}
                          {getAthleteAccessStatus(athlete) === "INVITE_PENDING"
                            ? " · Convite pendente"
                            : getAthleteAccessStatus(athlete) === "NO_ACCESS"
                              ? " · Sem acesso"
                              : ""}
                        </span>
                      </span>
                      <StatusBadge status={athlete.status} />
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          )}
        </div>
      )}

      <ul className="home-cards">
        {SHORTCUTS.map((item) => (
          <li key={item.to}>
            <Link to={item.to} className="home-cards__card">
              <span className="home-cards__icon">
                <Icon name={item.icon} size={18} />
              </span>
              <span className="home-cards__body">
                <span className="home-cards__title">{item.title}</span>
                <span className="home-cards__text">{item.text}</span>
              </span>
              <Icon name="chevron-right" size={16} className="home-cards__arrow" />
            </Link>
          </li>
        ))}
      </ul>
    </AppShell>
  );
}
