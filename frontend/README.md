# ProCoach — Frontend

SPA em React + TypeScript + Vite. Cobre a `T-006` (setup + design system base) e
a `T-011` (telas de login/registro/MFA + rotas por papel) do `TASKS.md`.

## Stack

- **Vite + React 18 + TypeScript**
- **React Router v6** — rotas
- **TanStack Query** — estado de servidor / chamadas à API
- **React Hook Form + Zod** — formulários e validação
- **Axios** — cliente HTTP (`src/lib/api-client.ts`), com proxy de `/api` para
  `http://localhost:8080` (o núcleo Java) em dev — ver `vite.config.ts`.

Sem UI kit de terceiros (MUI, Chakra etc.) de propósito: os componentes em
`src/components/ui` são simples e seguem os design tokens em
`src/styles/tokens.css`, para não herdar a estética genérica desses kits.

## Setup

```bash
npm install
cp .env.example .env
npm run dev
```

Abre em `http://localhost:5173`. Para as chamadas de API funcionarem de
verdade, o núcleo Java (`procoach` — ver repositório do backend) precisa
estar rodando em `localhost:8080`.

## Estrutura

```
src/
├── components/
│   ├── ui/            # Button, Field, AuthLayout — componentes base
│   └── ProtectedRoute.tsx
├── lib/
│   ├── api-client.ts  # axios + interceptors (token, 401)
│   └── auth.ts        # hooks de login/MFA (RF-01)
├── pages/
│   ├── LoginPage.tsx  # fluxo de 2 passos: senha -> MFA
│   └── DashboardPage.tsx  # placeholder pós-login
└── styles/
    ├── tokens.css      # cor, tipografia, espaçamento
    └── global.css      # reset + base
```

## Design

Conceito: "ledger clínico" — o produto é sobre evidência, versionamento e
auditoria, então a estética evita o padrão genérico de app de academia
(gradientes, cards arredondados idênticos) e usa o próprio mecanismo do
produto (histórico de versões/auditoria) como elemento visual no painel de
login (`AuthLayout.tsx`).

- Tipografia: **Space Grotesk** (display), **Inter** (corpo/UI), **IBM Plex
  Mono** (dados reais: IDs, versões, timestamps — nunca decorativo).
- Cor: base grafite claro, navy profundo como ação primária, cobre como
  destaque pontual.

## Integração com o núcleo (autenticação e painel admin — T-008/T-011/US-043)

A autenticação consome os endpoints reais do módulo `com.fitness.procoach.security`
(Spring Security + JWT), documentados no Swagger do núcleo (`/swagger-ui.html`):

- `POST /api/v1/auth/login` — aceita e-mail ou usuário (`admin`) + senha e devolve `accessToken`/`refreshToken`.
- `POST /api/v1/auth/refresh` — renova a sessão (recusa tokens anteriores à troca/reset de senha ou coaches suspensos/arquivados).
- **Onboarding de coach é convite-only (US-043):** o cadastro público (`/registro` e `POST /api/v1/auth/register`) foi removido. Novos coaches são criados pelo administrador em `/admin/coaches` e ativam o acesso via link de uso único `/convite-coach/:token` (`GET/POST /api/v1/auth/coach-invites/{token}`).

O `src/lib/api-client.ts` anexa `Authorization: Bearer <token>` em toda requisição, limpa a sessão em `401` e redireciona para `/admin/alterar-senha` em `403 PASSWORD_CHANGE_REQUIRED`. O `ProtectedRoute`/`RoleRedirect` usam o claim `role` do JWT apenas para navegação (`ADMIN` → `/admin`, `COACH` → `/coach`, `ATHLETE` → `/athlete`) — a autorização real é sempre validada no núcleo (RBAC, RN-01).

## Modo standalone com mocks (MSW)

Para desenvolver ou demonstrar todas as personas sem subir o backend Java:

```bash
npm run dev:mocks
```

Os mocks em `src/mocks/` são carregados **apenas** quando `VITE_USE_MOCKS === "true"` (preservando o *tree-shaking* do build de produção) e trazem seed com múltiplos coaches (ativo com atletas, convite pendente, suspenso e arquivado), atletas isolados por `coachId` e 2 contas administrativas:

- **Admin:** `admin` (`admin@procoach.local`) / senha `procoach` (ou `beatriz.admin` / `senha-inicial` para testar a troca obrigatória de senha).
- **Coach:** `coach@procoach.app` (qualquer senha exceto `wrong`).
- **Atleta:** `lucas@procoach.app` (qualquer senha exceto `wrong`).
- O `MockBanner` no topo permite alternar rapidamente entre **Admin**, **Coach**, **Atleta** e resetar os dados em memória.

## Testes automatizados e E2E (Playwright)

```bash
npm test                                    # Vitest (unitários, telas e camada MSW)
npm run lint                                # ESLint
npm run build                               # TypeScript + Vite build de produção
npx playwright install chromium             # apenas na primeira execução local
npm run test:e2e                            # toda a suíte E2E (admin, convites, treinos)
npx playwright test admin-panel.spec.ts     # spec específico (ex.: Painel Admin US-043)
```

O `playwright.config.ts` sobe automaticamente o backend Java com H2 em memória (`127.0.0.1:8080`, criando o admin default `admin`/`procoach`) e o Vite (`127.0.0.1:5173`). Para rodar em um ambiente limpo, certifique-se de que as portas `8080` e `5173` estejam livres (ou pare instâncias anteriores do backend, já que a troca de senha do admin persiste enquanto o processo H2 estiver ativo). No CI (`.github/workflows/ci.yml`), o job `e2e` executa `npm run test:e2e` em cada PR/push na `main` e publica `playwright-report` + traces em caso de falha. Checklist completo de aceite da US-043 em [`../docs/qa/us-043-checklist.md`](../docs/qa/us-043-checklist.md).

## Próximos passos (backlog)

Depois do login, as próximas telas de front no `TASKS.md`, em ordem:

- `T-019` — formulário de cadastro de atleta
- `T-022` — listagem/detalhe do atleta + troca de status
- `T-027` — avaliação física + gráficos de evolução
- `T-034` — editor de dieta + versões + aprovação
- `T-040` — biblioteca + montagem de treino/periodização

Peça ao agente uma tela por vez, reaproveitando os componentes de
`src/components/ui` e os tokens de `src/styles/tokens.css` — não crie um
novo sistema de design a cada tela.

## Container e configuração de API (T-100 / T-101)

### Decisão de arquitetura: *same-origin* com proxy reverso (`/api/`)

No build em container, mantemos o padrão **`VITE_API_BASE_URL=/api/v1`** (relativo) e **`VITE_USE_MOCKS=false`**, delegando o encaminhamento de `/api/*` para o Nginx (`nginx.conf.template` → `BACKEND_ORIGIN`).

| Abordagem | Trade-off |
| :--- | :--- |
| **Same-origin (`/api/v1` + proxy Nginx)** *(adotada)* | Elimina CORS no backend; mantém paridade exata com o proxy do Vite em dev (inclusive `/api/v1/training/*` e `/api/v1/library/*`); preserva o cache offline do Service Worker (`sw.js`); permite trocar `BACKEND_ORIGIN` em **runtime** sem rebuildar a imagem. |
| **URL absoluta via build arg (`VITE_API_BASE_URL=https://...`)** | Fica congelada no bundle em **build-time**; exige configuração de CORS no Spring Security e impede o cache same-origin do `sw.js`. Útil apenas em hospedagem estática sem proxy reverso. |

- **Mocks em produção:** `VITE_USE_MOCKS` tem padrão `false` no `Dockerfile` e `dist/mockServiceWorker.js` é removido do artefato final quando mocks não estão habilitados.
- **401 / 403:** `proxy_intercept_errors off` preserva status e payload do backend, mantendo o refresh lock (`api-client.ts`) e o `GlobalForbiddenBanner` idênticos ao dev local.

### Build e execução do container

```bash
# Build (executa npm ci, lint e build de produção)
docker build -t procoach-frontend ./frontend

# Execução (porta 8080 non-root; aponte BACKEND_ORIGIN para o serviço/host da API)
docker run -d --name procoach-frontend \
  -p 8080:8080 \
  -e BACKEND_ORIGIN=http://host.docker.internal:8080 \
  procoach-frontend
```

Healthcheck disponível em `GET /healthz` (`200 ok`). Rotas profundas da SPA (`/coach/athletes`, `/athlete/treino`, `/convite/:token`) respondem `index.html` via `try_files`.
