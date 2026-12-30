# ProCoach — Guia para Agentes

## Regras do projeto

- **Decisão do coach:** a plataforma é coach-led; qualquer recurso de IA/RAG é apenas consultivo e read-only.
- **Versionamento imutável:** nunca sobrescrever `Diet`, `TrainingPlan` ou `Assessment` — sempre criar nova versão encadeada.
- **Auditoria e exclusão:** operações de escrita relevantes devem registrar `AuditLog` (append-only); exclusões são sempre **soft-delete**.
- **Fronteiras Spring Modulith (`com.fitness.procoach.<modulo>`):** pacotes `*/domain` são livres de Spring/JPA; comunicação entre módulos ocorre apenas por fachadas públicas (`application`), portas ou eventos pós-commit; referências entre agregados são sempre por `UUID`.
- **Autorização:** RBAC (`ROLE_ADMIN` / `ROLE_COACH` / `ROLE_ATHLETE`) e isolamento multi-tenant são sempre validados no backend; o frontend apenas reflete UI e trata `401`/`403`.
- **Frontend sem UI kit externo:** reutilizar `frontend/src/components/ui` e tokens de `frontend/src/styles/tokens.css`, seguindo a ordem `src/components/ui` → `src/lib/*` → `src/pages/*` → `src/App.tsx`.

## Onde ler antes de agir

- **Backend:** leia `backend/AGENTS.md`, `backend/SPEC.md` e `backend/USER_STORIES.md` antes de implementar tasks de API/domínio. Consulte primeiro o grafo do backend em `graphify-out/graph.json` (`graphify explain`, `graphify callers`, `graphify path`, `graphify tests`, `graphify query`) para mapear dependências e impacto antes de fazer greps amplos.
- **Frontend:** leia `frontend/AGENTS.md` e `frontend/README.md` antes de criar telas ou hooks.
- **Nutrição:** leia `docs/nutricao-plano-alimentar.md` ao trabalhar em dieta, refeições, macros ou balanço energético.
- **Backlog e status vivo:** **GitHub Issues** (`vinialeixo/procoach-app`, via `gh`) é a **fonte única de verdade** para status (aberta/fechada), bloqueadores (`blocked_by`) e labels de triagem. Os arquivos `TASKS.md`, `backend/TASKS.md` e `frontend/TASKS.md` servem apenas como mapa/índice de roadmap (IDs `T-xxx`/`M2-xxx`, épicos e sprints); não é necessário sincronizar checkboxes manualmente a cada PR (use `Closes #<n>` no PR).

## Verificação antes de concluir

- **Backend:** `cd backend && ./mvnw test` (inclui `ModulithArchitectureTest`) e, na raiz do repo, `graphify update .` para manter `graphify-out/` atualizado (AST local, sem custo de API; respeita `.graphifyignore`).
- **Frontend:** `cd frontend && npm test && npm run build && npm run lint`.

## Agent skills

### Issue tracker

Issues and specs live as GitHub issues in `vinialeixo/procoach-app` (managed via `gh`). See `docs/agents/issue-tracker.md`.

### Triage labels

Standard 5-label triage vocabulary (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context layout (`GLOSSARY.md` and `docs/adr/` at the repo root). See `docs/agents/domain.md`.

### Task queue & multi-agent orchestration

To pull unblocked `ready-for-agent` issues (single task or parallel batch), claim them (`in-progress`), validate, and open a PR with `Closes #<n>`, follow `.agents/skills/pull-task/SKILL.md` and use `scripts/agent-queue.ps1` (`list` / `claim` / `release`). Worktree defaults for Orca live in `orca.yaml` and `.worktreeinclude`.
