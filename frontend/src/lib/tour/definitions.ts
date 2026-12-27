import type { Role } from "@/lib/auth";

export type TourStep = {
  id: string;
  /** Valor do atributo `data-tour` do elemento em destaque. Omitido = cartão central. */
  target?: string;
  title: string;
  body: string;
  badge?: string;
};

export const TOUR_HOME_ROUTE: Record<Role, string> = {
  COACH: "/coach",
  ATHLETE: "/athlete",
  ADMIN: "/admin",
};

export const TOUR_WELCOME_COPY: Record<
  Role,
  { title: string; body: string; duration: string }
> = {
  COACH: {
    title: "Bem-vindo ao ProCoach",
    body: "Quer fazer um tour rápido de 1 minuto pelo painel? Vamos mostrar onde ficam a carteira, os protocolos versionados e as pendências do dia.",
    duration: "~1 min",
  },
  ATHLETE: {
    title: "Bem-vindo(a) ao ProCoach",
    body: "Aqui você acompanha o treino, a dieta e as avaliações que seu coach montou para você — tudo em modo somente leitura.",
    duration: "~45 seg",
  },
  ADMIN: {
    title: "Bem-vindo ao painel administrativo",
    body: "Um tour rápido pelos indicadores da plataforma, convites de coaches e gestão de contas administrativas.",
    duration: "~45 seg",
  },
};

export const TOUR_STEPS_BY_ROLE: Record<Role, TourStep[]> = {
  COACH: [
    {
      id: "coach-pulse",
      target: "coach-pulse",
      badge: "Carteira",
      title: "Pulso da carteira",
      body: "Acompanhe atletas ativos, pendências de acesso e históricos pausados em um relance.",
    },
    {
      id: "coach-inbox",
      target: "coach-inbox",
      badge: "Ação rápida",
      title: "Inbox de atenção",
      body: "Convites expirando ou atletas sem acesso ao app aparecem aqui para você agir sem procurar.",
    },
    {
      id: "coach-new-athlete",
      target: "coach-new-athlete",
      badge: "Primeiro passo",
      title: "Cadastre um atleta",
      body: "Comece por aqui: cadastre a ficha e gere um convite de uso único válido por 7 dias.",
    },
    {
      id: "coach-nav-athletes",
      target: "nav-coach-athletes",
      badge: "Hub clínico",
      title: "Atletas",
      body: "A ficha do atleta reúne avaliações físicas, dietas, treinos e o contexto clínico vivo no mesmo lugar.",
    },
    {
      id: "coach-nav-training",
      target: "nav-coach-training",
      badge: "Prescrição",
      title: "Treinos e biblioteca",
      body: "Monte periodizações, sessões e planos versionados a partir da sua biblioteca de exercícios.",
    },
    {
      id: "coach-immutability",
      badge: "Princípio do ProCoach",
      title: "Nada é sobrescrito",
      body: "Dietas, planos de treino e avaliações nunca são sobrescritos: cada ajuste cria uma nova versão com motivo registrado. A decisão é sempre sua.",
    },
    {
      id: "coach-replay",
      target: "rail-tour-replay",
      badge: "Sempre à mão",
      title: "Rever quando quiser",
      body: "Você pode abrir este tour novamente a qualquer momento clicando aqui.",
    },
  ],
  ATHLETE: [
    {
      id: "athlete-today",
      target: "athlete-today",
      badge: "Hoje",
      title: "Seu protocolo de hoje",
      body: "Veja o treino do dia e a próxima refeição direto na tela inicial. Tudo aqui é somente leitura — seu coach mantém os planos atualizados.",
    },
    {
      id: "athlete-nav-diet",
      target: "nav-athlete-dieta",
      badge: "Nutrição",
      title: "Dieta aprovada",
      body: "Consulte refeições, quantidades e lista de compras da versão aprovada pelo seu coach.",
    },
    {
      id: "athlete-nav-training",
      target: "nav-athlete-treino",
      badge: "Treino",
      title: "Plano de treino",
      body: "Acesse as sessões da semana, séries, repetições e observações de execução.",
    },
    {
      id: "athlete-nav-assessments",
      target: "nav-athlete-avaliacoes",
      badge: "Evolução",
      title: "Avaliações físicas",
      body: "Acompanhe o histórico de peso, medidas e composição corporal ao longo do tempo.",
    },
    {
      id: "athlete-nav-notifications",
      target: "nav-athlete-avisos",
      badge: "Avisos",
      title: "Preferências de aviso",
      body: "Escolha como deseja receber os avisos do seu coach por e-mail ou notificação.",
    },
    {
      id: "athlete-replay",
      target: "rail-tour-replay",
      badge: "Sempre à mão",
      title: "Rever quando quiser",
      body: "Precisa lembrar onde fica algo? Reabra o tour a qualquer momento por aqui.",
    },
  ],
  ADMIN: [
    {
      id: "admin-kpis",
      target: "admin-kpis",
      badge: "Visão geral",
      title: "Indicadores da plataforma",
      body: "Monitore coaches ativos, convites pendentes, contas suspensas e o total de atletas ativos.",
    },
    {
      id: "admin-new-coach",
      target: "admin-new-coach",
      badge: "Onboarding",
      title: "Convidar novo coach",
      body: "Novos coaches entram apenas por convite. Crie a conta aqui e compartilhe o link de ativação.",
    },
    {
      id: "admin-attention",
      target: "admin-attention",
      badge: "Operação",
      title: "Atenção operacional",
      body: "Convites expirados, coaches sem atletas ou contas suspensas ficam destacados para ação rápida.",
    },
    {
      id: "admin-nav-coaches",
      target: "nav-admin-coaches",
      badge: "Gestão",
      title: "Coaches e administradores",
      body: "Use o menu lateral para gerenciar carteiras de coaches e contas administrativas.",
    },
    {
      id: "admin-replay",
      target: "rail-tour-replay",
      badge: "Sempre à mão",
      title: "Rever quando quiser",
      body: "Reabra este tour a qualquer momento clicando aqui.",
    },
  ],
};

/**
 * Converte o `href` de um item de navegação do `AppShell` no identificador
 * `data-tour` correspondente (ex.: `/coach/athletes` -> `nav-coach-athletes`).
 */
export function navTourId(href: string): string {
  const clean = href.replace(/^\/+|\/+$/g, "").replace(/\//g, "-");
  return `nav-${clean || "home"}`;
}

/**
 * O disparo automático do tour só ocorre na home do papel autenticado,
 * nunca em rotas públicas/sensíveis nem quando `mustChangePassword` está ativo.
 */
export function isTourAutoEligible(
  pathname: string,
  role: Role | null,
  mustChangePwd: boolean
): boolean {
  if (!role || mustChangePwd) return false;
  return pathname === TOUR_HOME_ROUTE[role];
}
