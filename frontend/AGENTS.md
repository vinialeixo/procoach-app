# AGENTS.md — Frontend (ProCoach)

> Regras globais do projeto, invariantes de domínio e fonte de verdade de tasks ficam em [`../AGENTS.md`](../AGENTS.md).
> Antes de implementar telas ou hooks, consulte [`README.md`](README.md), [`TASKS.md`](TASKS.md) e o [`../DESIGN.md`](../DESIGN.md).

## Convenções do Frontend (`frontend/`)

- **Stack:** React 19, TypeScript, Vite, React Router 7, TanStack Query 5, React Hook Form + Zod, Axios.
- **Sem UI kit externo:** não usar MUI/Chakra; reutilizar componentes de `src/components/ui` (`Button`, `ButtonLink`, `Field`, `SelectField`, `Modal`, `DataTable`, `StatusBadge`, `StateMessage`) e os design tokens de `src/styles/tokens.css`.
- **Autorização:** nunca decidir autorização no front; o backend valida RBAC (`ROLE_ADMIN`, `ROLE_COACH`, `ROLE_ATHLETE`) e isolamento multi-tenant. O front apenas oculta UI conforme o papel no JWT e reage a `401`/`403`.
- **Contratos em desenvolvimento:** se um endpoint ainda não existir no backend, documentar a suposição no código (ver `src/lib/auth.ts` como referência) e nunca mascarar erros com fallbacks silenciosos quando o contrato real já existir.
- **Ordem de implementação:** componente de UI reutilizável (`src/components/ui`) → hook/serviço (`src/lib`) → página (`src/pages`) → rota (`src/App.tsx`).
- **Mocks MSW sincronizados (`src/mocks/`):** ao adicionar ou alterar endpoints, DTOs ou regras de domínio em `src/lib/*.ts`, atualize também `src/mocks/db.ts`, os handlers em `src/mocks/handlers/*.handlers.ts` e os testes em `src/mocks/mocks.test.ts` para manter o modo standalone (`npm run dev:mocks`) fiel ao contrato real. Nunca importe `msw` ou `src/mocks/` fora do carregamento condicional de `VITE_USE_MOCKS === "true"` para preservar o *tree-shaking* do build de produção.

## Fluxo de execução no Frontend

1. Confira o ticket vivo no GitHub Issues (fonte única de verdade para status e bloqueios; ver [`../docs/agents/issue-tracker.md`](../docs/agents/issue-tracker.md)) e consulte os critérios de aceite em [`../backend/USER_STORIES.md`](../backend/USER_STORIES.md) e [`TASKS.md`](TASKS.md) quando aplicável.
2. Siga a ordem de camadas: `src/components/ui` → `src/lib/*` → `src/pages/*` → `src/App.tsx`.
3. Mantenha `src/mocks/` sincronizado com mudanças de contrato.
4. Escreva/atualize testes unitários e de integração (Vitest) e E2E (Playwright) quando aplicável.
5. Antes de concluir, rode `npm test && npm run build && npm run lint`.

## Comandos úteis

```bash
npm run dev       # sobe Vite na porta 5173 (proxy /api -> localhost:8080)
npm run dev:mocks # sobe Vite em modo standalone com mocks MSW
npm test          # Vitest (testes unitários e de integração)
npm run build     # tsc -b + build de produção
npm run lint      # ESLint
npm run test:e2e  # Playwright E2E
```
