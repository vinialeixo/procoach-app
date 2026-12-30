---
name: pull-task
description: >-
  Puxa automaticamente uma ou mais issues prontas (`ready-for-agent`, sem bloqueadores)
  do GitHub Issues do ProCoach, faz claim (`in-progress`), executa em branch/worktree
  isolado seguindo as regras do projeto, valida testes/lint/graphify e abre Pull Request
  com `Closes #<n>`. Use quando o usuario pedir para puxar a proxima task, trabalhar na
  fila de issues, ou orquestrar varias issues em paralelo.
---

# Pull Task — Orquestracao de Fila do ProCoach

Esta skill padroniza como puxar, executar e finalizar tasks do backlog no GitHub Issues
(`vinialeixo/procoach-app`), funcionando tanto em **modo individual** (Antigravity ou Orca)
quanto em **modo coordenador multi-agente** (1 chat puxando N issues em paralelo).

---

## Modo 1: Executar 1 issue (individual ou worker)

Use este fluxo quando for executar uma unica issue (proxima da fila ou um `#<n>` especifico).

### 1. Selecionar e fazer claim da issue
- Para descobrir a proxima issue disponivel:
  ```powershell
  .\scripts\agent-queue.ps1 list -Limit 10 -Json
  ```
- Escolha a issue de maior prioridade (ou a que o usuario indicou) e faca o **claim imediato** para evitar colisao com outros agentes:
  ```powershell
  .\scripts\agent-queue.ps1 claim -Issue <n> -Json
  ```
  - Se o `claim` falhar (bloqueada ou ja `in-progress`), pegue a proxima da lista ou avise o usuario.

### 2. Isolar branch / worktree
- Se ja estiver em um worktree dedicado (ex.: criado pelo **Orca** ou subagente com `workspace: "share"`/`"branch"`), verifique a branch atual (`git branch --show-current`). Se estiver em `main` ou detached HEAD, crie a branch sugerida pelo script:
  ```powershell
  git checkout -b feat/issue-<n>-<slug>
  ```
  *(Use prefixo `fix/` para bugs ou `chore/`/`docs/` quando fizer mais sentido.)*

### 3. Ler o contexto obrigatorio antes de codar
Siga [AGENTS.md](../../../AGENTS.md):
- **Backend:** leia `backend/AGENTS.md`, `backend/SPEC.md` e `backend/USER_STORIES.md` (no que tocar a issue) e consulte `graphify-out/graph.json` (`graphify query` / `graphify explain` / `graphify callers`) antes de greps amplos.
- **Frontend:** leia `frontend/AGENTS.md` e `frontend/README.md`.
- **Nutricao:** leia `docs/nutricao-plano-alimentar.md` se envolver dieta, refeicoes, macros ou balanco energetico.

### 4. Implementar respeitando as invariantes
- Decisao sempre coach-led (IA/RAG apenas consultivo/read-only).
- Versionamento imutavel para `Diet`, `TrainingPlan` e `Assessment`.
- Operacoes de escrita relevantes registram `AuditLog` (append-only); exclusoes sao sempre **soft-delete**.
- Fronteiras Spring Modulith (`*/domain` sem Spring/JPA; comunicacao entre modulos via fachadas/portas/eventos; referencias entre agregados por `UUID`).
- RBAC e isolamento multi-tenant sempre validados no backend.
- Frontend sem UI kit externo (`frontend/src/components/ui` + `frontend/src/styles/tokens.css`).

### 5. Verificar antes de abrir PR
Execute apenas os checks pertinentes ao que foi alterado (ou ambos se tocou full-stack):
- **Backend:**
  ```powershell
  Push-Location backend; .\mvnw.cmd test; Pop-Location
  graphify update .
  ```
- **Frontend:**
  ```powershell
  Push-Location frontend; npm test; npm run build; npm run lint; Pop-Location
  ```
Se algum teste ou lint falhar, corrija antes de commitar.

### 6. Commit, Push e Pull Request
1. Faca commit atomico e claro (ex.: `feat(backend): ... (#<n>)`).
2. Faca push da branch:
   ```powershell
   git push -u origin HEAD
   ```
3. Abra o Pull Request **pronto para revisao** fechando a issue automaticamente:
   ```powershell
   gh pr create --title "<titulo claro>" --body "Closes #<n>

## Resumo
- ...

## Verificacao
- [x] Testes executados e aprovados"
   ```
4. Mova o card da issue para **In review** no board (Project #5):
   ```powershell
   .\scripts\agent-queue.ps1 review -Issue <n>
   ```
5. Informe ao usuario o link do PR e um resumo curto.

### Se ficar bloqueado
Nunca deixe a issue presa em `in-progress`:
```powershell
.\scripts\agent-queue.ps1 release -Issue <n> -Reason "<motivo objetivo do bloqueio>"
```
E reporte o bloqueio claramente ao usuario.

---

## Modo 2: Orquestrador Multi-Agente (1 chat puxando N issues em paralelo)

Use este fluxo quando o usuario pedir para **puxar varias tasks de uma vez** (ex.: *"puxe as proximas 3 tasks"* ou *"orquestre a fila"*).

1. **Consultar a fila completa:**
   ```powershell
   .\scripts\agent-queue.ps1 list -Limit 15 -Json
   ```
2. **Selecionar um lote sem conflito de arquivos:**
   - Escolha ate `N` issues (padrao: 2 a 3) que toquem areas independentes (ex.: 1 de `frontend`, 1 de um modulo de `backend`, 1 de outro modulo de `backend`).
   - Evite disparar em paralelo duas issues que alterem o mesmo modulo ou os mesmos arquivos centrais.
3. **Fazer claim de todas as issues do lote antes de disparar os workers:**
   ```powershell
   .\scripts\agent-queue.ps1 claim -Issue <n>
   ```
4. **Despachar 1 worker isolado por issue:**
   - No Antigravity: use `invoke_subagent` (`TypeName: "self"`, `Workspace: "share"` ou `"branch"`, um `Role` distinto por issue) passando no `Prompt`:
     - Numero, titulo, descricao completa e branch sugerida da issue ja reivindicada.
     - Instrucao explicita para seguir os passos 2 a 6 de `.agents/skills/pull-task/SKILL.md` (nao precisa refazer o `claim`).
     - Instrucao para retornar o link do PR aberto, resumo das mudancas e resultado dos testes (ou chamar `release` em caso de bloqueio).
5. **Consolidar a entrega para o usuario:**
   Quando todos os workers responderem, apresente uma unica tabela com:
   - Issue `#<n>`
   - Branch / Link do PR
   - Status dos testes (`mvnw test` / `npm test` / `lint`)
   - Pontos que merecem atencao na revisao.
