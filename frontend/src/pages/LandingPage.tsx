import { useEffect, useState, type KeyboardEvent } from "react";
import { Link } from "react-router-dom";
import { BrandMark } from "@/components/ui/BrandMark";
import { getRole, homeForRole, isAuthenticated, mustChangePassword } from "@/lib/auth";
import "./LandingPage.css";

type ExperienceTab = "coach" | "athlete";

interface HeroMetricSpec {
  id: "weight" | "get" | "balance";
  label: string;
  target: number;
  decimals: number;
  suffix: string;
  live?: boolean;
}

const HERO_METRICS: readonly HeroMetricSpec[] = [
  { id: "weight", label: "Peso atual", target: 78.4, decimals: 1, suffix: " kg" },
  { id: "get", label: "GET integrado", target: 2620, decimals: 0, suffix: " kcal" },
  {
    id: "balance",
    label: "Balanço real",
    target: -470,
    decimals: 0,
    suffix: " kcal",
    live: true,
  },
];

function formatMetric(value: number, decimals: number, suffix: string): string {
  const safeValue = Object.is(value, -0) || Math.abs(value) < Number.EPSILON ? 0 : value;
  const formatted = safeValue.toLocaleString("pt-BR", {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  });
  return `${formatted}${suffix}`;
}

function buildMetricMap(factor: number): Record<HeroMetricSpec["id"], string> {
  return HERO_METRICS.reduce(
    (acc, metric) => {
      acc[metric.id] = formatMetric(metric.target * factor, metric.decimals, metric.suffix);
      return acc;
    },
    {} as Record<HeroMetricSpec["id"], string>
  );
}

function prefersReducedMotion(): boolean {
  if (typeof window === "undefined" || typeof window.matchMedia !== "function") {
    return false;
  }
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

export function LandingPage() {
  const [activeTab, setActiveTab] = useState<ExperienceTab>("coach");
  const [metricValues, setMetricValues] = useState<Record<HeroMetricSpec["id"], string>>(() =>
    buildMetricMap(prefersReducedMotion() ? 1 : 0)
  );

  const authenticated = isAuthenticated();
  const role = getRole();
  const hasValidRole = authenticated && role !== null;
  const dashboardPath = !hasValidRole
    ? "/login"
    : role === "ADMIN" && mustChangePassword()
      ? "/admin/alterar-senha"
      : homeForRole(role);
  const authCtaLabel = hasValidRole ? "Ir para o meu painel" : "Entrar";

  useEffect(() => {
    document.documentElement.classList.add("lp-smooth-scroll");
    return () => {
      document.documentElement.classList.remove("lp-smooth-scroll");
    };
  }, []);

  useEffect(() => {
    if (prefersReducedMotion()) {
      return;
    }

    const durationMs = 700;
    const start = performance.now();
    let frameId = 0;

    function tick(now: number) {
      const progress = Math.min(1, (now - start) / durationMs);
      const eased = 1 - Math.pow(1 - progress, 3);

      setMetricValues(buildMetricMap(eased));

      if (progress < 1) {
        frameId = requestAnimationFrame(tick);
      }
    }

    frameId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frameId);
  }, []);

  function handleTabKeyDown(event: KeyboardEvent<HTMLButtonElement>, current: ExperienceTab) {
    if (event.key === "ArrowRight" || event.key === "ArrowLeft" || event.key === "Home" || event.key === "End") {
      event.preventDefault();
      const next: ExperienceTab =
        event.key === "Home"
          ? "coach"
          : event.key === "End"
            ? "athlete"
            : current === "coach"
              ? "athlete"
              : "coach";
      setActiveTab(next);
      document.getElementById(`tab-${next}`)?.focus();
    }
  }

  return (
    <div className="lp-page">
      <header className="lp-nav">
        <div className="lp-container lp-nav__inner">
          <a className="lp-brand" href="#topo">
            <BrandMark size={26} variant="on-dark" />
            ProCoach
          </a>

          <nav className="lp-nav__links" aria-label="Seções da página">
            <a href="#contraste">Por que mudar</a>
            <a href="#versionamento">Versionamento</a>
            <a href="#experiencia">Coach &amp; Atleta</a>
            <a href="#arquitetura">Princípios</a>
          </nav>

          <div className="lp-nav__actions">
            <Link className="lp-btn lp-btn--ghost-dark" to={dashboardPath}>
              {authCtaLabel}
            </Link>
            <a className="lp-btn lp-btn--rust lp-nav__cta-hide-xs" href="#acesso">
              Solicitar acesso
            </a>
          </div>
        </div>
      </header>

      <main>
        {/* 1. HERO */}
        <section id="topo" className="lp-hero">
          <div className="lp-container lp-grid-2 lp-hero__grid">
            <div>
              <p className="lp-hero__audience">
                Para preparadores físicos, coaches de fisiculturismo e nutricionistas esportivos
              </p>
              <h1 className="lp-h1">
                Planilhas esquecem o que funcionou. O ProCoach registra cada decisão.
              </h1>
              <p className="lp-hero__subtitle">
                Avaliações físicas imutáveis, dietas na tabela TACO, periodização de 8 semanas e
                gasto energético por METs conectados em um dossiê clínico — sem automação cega e
                sem sobrescrever o histórico do seu atleta.
              </p>
              <div className="lp-hero__ctas">
                <a className="lp-btn lp-btn--rust" href="#acesso">
                  Solicitar acesso ao piloto
                </a>
                <a className="lp-btn lp-btn--ghost-dark" href="#contraste">
                  Ver como funciona
                </a>
              </div>
            </div>

            <div className="lp-hero-dossier" aria-label="Exemplo de dossiê clínico vigente">
              <div className="lp-hero-dossier__head">
                <div>
                  <span className="lp-hero-dossier__label">Dossiê vigente · Cutting</span>
                  <strong className="lp-hero-dossier__name">Rafael Oliveira Costa</strong>
                </div>
                <span className="lp-tag lp-tag--rust">v2 &rarr; v3 Aprovada</span>
              </div>

              <div className="lp-hero-stats">
                {HERO_METRICS.map((metric) => (
                  <div
                    key={metric.id}
                    className={`lp-hero-stat-box${metric.live ? " lp-hero-stat-box--live" : ""}`}
                  >
                    <span className="lp-hero-dossier__label">{metric.label}</span>
                    <div
                      className={`lp-mono lp-hero-stat-box__val${
                        metric.live ? " lp-hero-stat-box__val--live" : ""
                      }`}
                    >
                      {metricValues[metric.id]}
                    </div>
                  </div>
                ))}
              </div>

              <div className="lp-mono lp-hero-timeline">
                <div className="lp-hero-timeline__row">
                  <span>15/12 · Avaliação física</span>
                  <span className="lp-text-emerald">-4,2 kg desde v1</span>
                </div>
                <div className="lp-hero-timeline__row">
                  <span>16/12 · Dieta v3 aprovada</span>
                  <span>2,2 g/kg P · TACO</span>
                </div>
                <div className="lp-hero-timeline__row">
                  <span>16/12 · Treino v2 publicado</span>
                  <span>64 séries/sem · MET 6</span>
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* 2. CONTRASTE ANTES x DEPOIS */}
        <section id="contraste" className="lp-section">
          <div className="lp-container">
            <div className="lp-contraste__head">
              <h2 className="lp-h2">
                Consultoria séria não cabe em <code>Dieta_Final_v4.xlsx</code> e áudio perdido no
                WhatsApp.
              </h2>
            </div>

            <div className="lp-grid-2 lp-grid-2--stretch">
              <div className="lp-card lp-card--before">
                <div className="lp-compare-head">
                  <strong className="lp-compare-title lp-compare-title--danger">
                    Antes · Fluxo fragmentado
                  </strong>
                  <span className="lp-mono lp-compare-meta lp-compare-meta--danger">
                    Sem rastreabilidade
                  </span>
                </div>
                <ul className="lp-compare-list">
                  <li>
                    <strong>Histórico apagado:</strong> você altera a dieta na aba e perde o que
                    funcionou há 6 semanas.
                  </li>
                  <li>
                    <strong>Treino e dieta desconectados:</strong> sobe o cardio do atleta, mas o
                    GET da dieta continua estático.
                  </li>
                  <li>
                    <strong>Dúvida diária no celular:</strong> confusão entre peso cru e cozido,
                    PDF antigo e falta de lista de compras.
                  </li>
                </ul>
              </div>

              <div className="lp-card lp-card--after">
                <div className="lp-compare-head">
                  <strong className="lp-compare-title lp-compare-title--emerald">
                    Depois · ProCoach Ledger
                  </strong>
                  <span className="lp-mono lp-compare-meta lp-compare-meta--dark">
                    Imutável &amp; integrado
                  </span>
                </div>
                <ul className="lp-compare-list">
                  <li>
                    <strong>Versões encadeadas:</strong> toda edição cria{" "}
                    <code>v1 &rarr; v2 &rarr; v3</code> com motivo e comparação lado a lado.
                  </li>
                  <li>
                    <strong>Gasto integrado por METs:</strong> TMB + NEAT + treino atualizam o
                    balanço energético em tempo real.
                  </li>
                  <li>
                    <strong>Publicação controlada:</strong> rascunhos ficam privados até o coach
                    aprovar a nova versão.
                  </li>
                </ul>
              </div>
            </div>
          </div>
        </section>

        {/* 3. FAIXA DEDICADA TRACK RUST — VERSIONAMENTO IMUTÁVEL */}
        <section id="versionamento" className="lp-rust-band">
          <div className="lp-container lp-grid-2 lp-rust-band__grid">
            <div>
              <h2 className="lp-h2" style={{ color: "#ffffff" }}>
                Nada é sobrescrito. Cada ajuste vira evidência comparável.
              </h2>
              <p className="lp-rust-band__copy">
                Dietas, planos de treino, avaliações físicas e exercícios da biblioteca nunca perdem
                o estado anterior. Quando um atleta responde acima ou abaixo do esperado, você
                compara exatamente o que mudou entre versões.
              </p>
              <div className="lp-mono lp-rust-band__meta">
                Snapshots TACO por alimento · Motivo de alteração obrigatório · AuditLog append-only
              </div>
            </div>

            <div className="lp-version-stack">
              <div className="lp-version-item lp-version-item--v1">
                <div className="lp-version-item__row">
                  <strong>v1 · Arquivada (somente leitura)</strong>
                  <span className="lp-mono">2.450 kcal</span>
                </div>
                <div className="lp-version-item__desc">
                  Base inicial preservada exatamente como foi entregue.
                </div>
              </div>

              <div className="lp-version-item lp-version-item--v2">
                <div className="lp-version-item__row">
                  <strong>v2 · Congelada (somente leitura)</strong>
                  <span className="lp-mono">2.280 kcal</span>
                </div>
                <div className="lp-version-item__desc">
                  Motivo: redução gradual após queda de 2,1 kg em 21 dias.
                </div>
              </div>

              <div className="lp-version-item lp-version-item--v3">
                <div className="lp-version-item__row">
                  <strong className="lp-version-title--success">v3 · Aprovada &amp; Vigente</strong>
                  <span className="lp-mono lp-version-kcal">2.150 kcal</span>
                </div>
                <div className="lp-version-item__desc">
                  Motivo: recompor déficit mantendo 2,2 g/kg de proteína.
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* 4. SWITCHER INTERATIVO ASSIMÉTRICO */}
        <section id="experiencia" className="lp-section lp-section--chalk">
          <div className="lp-container">
            <div className="lp-switcher-head">
              <h2 className="lp-h2">
                Um workbench denso para você. Um guia direto para o atleta.
              </h2>

              <div
                className="lp-switcher-wrap"
                role="tablist"
                aria-label="Alternar visão da plataforma"
              >
                <button
                  id="tab-coach"
                  type="button"
                  role="tab"
                  className="lp-switcher-btn"
                  aria-selected={activeTab === "coach"}
                  aria-controls="panel-coach"
                  tabIndex={activeTab === "coach" ? 0 : -1}
                  onClick={() => setActiveTab("coach")}
                  onKeyDown={(e) => handleTabKeyDown(e, "coach")}
                >
                  Visão do Coach
                </button>
                <button
                  id="tab-athlete"
                  type="button"
                  role="tab"
                  className="lp-switcher-btn"
                  aria-selected={activeTab === "athlete"}
                  aria-controls="panel-athlete"
                  tabIndex={activeTab === "athlete" ? 0 : -1}
                  onClick={() => setActiveTab("athlete")}
                  onKeyDown={(e) => handleTabKeyDown(e, "athlete")}
                >
                  Visão do Atleta
                </button>
              </div>
            </div>

            <div
              id="panel-coach"
              role="tabpanel"
              aria-labelledby="tab-coach"
              hidden={activeTab !== "coach"}
              className={`lp-switcher-panel lp-grid-2 lp-grid-2--asym lp-grid-2--stretch${
                activeTab === "coach" ? " is-active" : ""
              }`}
            >
              <div className="lp-card lp-card--muted">
                <strong className="lp-panel-title">Mesa de prescrição integrada</strong>

                <div className="lp-mini-grid">
                  <div className="lp-mini-box">
                    <span className="lp-mini-label">Motor Metabólico</span>
                    <strong className="lp-mono lp-mini-value">TMB + NEAT + METs</strong>
                    <span className="lp-mini-sub lp-mini-sub--success">
                      Harris, Mifflin ou Katch-McArdle
                    </span>
                  </div>

                  <div className="lp-mini-box">
                    <span className="lp-mini-label">Periodização 8 Semanas</span>
                    <strong className="lp-mono lp-mini-value">64 séries/semana</strong>
                    <span className="lp-mini-sub">Base · Choque · Deload</span>
                  </div>
                </div>

                <p className="lp-panel-copy">
                  Monte refeições pela tabela TACO com porcionamento por unidade, duplique
                  estruturas em 1 clique, visualize avisos 4/4/9 sem bloqueio e acompanhe séries
                  efetivas por grupo muscular.
                </p>
              </div>

              <div className="lp-card lp-card--after lp-card--stack">
                <div>
                  <span className="lp-tag lp-tag--emerald">Controle de Carteira</span>
                  <h3 className="lp-dark-heading">Compare avaliações lado a lado</h3>
                  <p className="lp-dark-copy">
                    Acompanhe peso, % de gordura, cintura e GET integrado em ordem cronológica
                    antes de gerar a próxima versão do protocolo.
                  </p>
                </div>
                <div className="lp-mono lp-dark-footnote">
                  &Delta; Peso -4,2 kg · &Delta; Cintura -5,5 cm · Prot 2,2 g/kg
                </div>
              </div>
            </div>

            <div
              id="panel-athlete"
              role="tabpanel"
              aria-labelledby="tab-athlete"
              hidden={activeTab !== "athlete"}
              className={`lp-switcher-panel lp-grid-2 lp-grid-2--asym-rev lp-grid-2--stretch${
                activeTab === "athlete" ? " is-active" : ""
              }`}
            >
              <div className="lp-card lp-card--after">
                <span className="lp-tag lp-tag--rust">Mobile na Academia</span>
                <h3 className="lp-dark-heading">Treino de hoje · Upper A</h3>
                <div className="lp-mono lp-athlete-timeline">
                  <div>Supino inclinado · 4x 8–10 · RIR 1 · 90s</div>
                  <div>Remada curvada · 4x 8–12 · Cadência 3010</div>
                  <div>Elevação lateral · 4x 12–15 · Drop-set</div>
                </div>
              </div>

              <div className="lp-card lp-card--muted lp-card--stack">
                <div>
                  <strong className="lp-panel-title">
                    Na cozinha: clareza total sem mandar mensagem toda hora
                  </strong>
                  <p className="lp-panel-copy">
                    O atleta enxerga apenas a versão aprovada pelo coach: horários das refeições,
                    peso cru ou cozido estimado, medida caseira, suplementos separados e lista de
                    compras pronta para impressão/PDF.
                  </p>
                </div>
                <div className="lp-mono lp-athlete-footnote">
                  Acesso por convite único · Notificações quando o treino ativo muda
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* 5. PRINCÍPIOS EDITORIAIS & CTA FINAL */}
        <section id="arquitetura" className="lp-section">
          <div className="lp-container">
            <h2 className="lp-h2 lp-section-title--spaced">
              Por que coaches escolhem o ProCoach
            </h2>

            <div className="lp-spec-list">
              <div className="lp-spec-row">
                <div className="lp-spec-row__key">100% Coach-Led</div>
                <p className="lp-spec-row__desc">
                  O sistema calcula, cruza dados e aponta inconsistências; quem decide, aprova e
                  assina cada protocolo é exclusivamente o profissional.
                </p>
              </div>
              <div className="lp-spec-row">
                <div className="lp-spec-row__key">Carteira Isolada</div>
                <p className="lp-spec-row__desc">
                  Multi-tenancy rigoroso: seus atletas, sua biblioteca de exercícios versionada e
                  seus protocolos pertencem apenas à sua conta.
                </p>
              </div>
              <div className="lp-spec-row">
                <div className="lp-spec-row__key">Rigor de Federação</div>
                <p className="lp-spec-row__desc">
                  Tipografia tabular para cargas, macronutrientes e datas, eliminando ruído visual
                  durante consultas e revisões.
                </p>
              </div>
            </div>

            <div id="acesso" className="lp-card lp-cta-box">
              <h2 className="lp-h2 lp-cta-box__title">
                Eleve o padrão técnico da sua consultoria.
              </h2>
              <p className="lp-cta-box__subtitle">
                Onboarding controlado por convite, com ambiente completo para avaliar, prescrever e
                versionar seus atletas.
              </p>
              <div className="lp-cta-box__actions">
                <Link className="lp-btn lp-btn--rust" to="/login?reason=invite-only">
                  Solicitar acesso de coach
                </Link>
                <Link className="lp-btn lp-btn--ghost-dark" to={dashboardPath}>
                  {hasValidRole ? "Ir para o meu painel" : "Já tenho conta → Entrar"}
                </Link>
              </div>
            </div>
          </div>
        </section>
      </main>

      <footer className="lp-footer">
        <div className="lp-container lp-footer__inner">
          <span>
            <strong>ProCoach</strong> · Ledger Clínico para Treinamento e Nutrição Esportiva
          </span>
          <span className="lp-mono">Coach-led · Versionamento Imutável · AuditLog</span>
        </div>
      </footer>
    </div>
  );
}
