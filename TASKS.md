# ProCoach — Backlog de Tasks (execução)

> Fonte: planilha de tasks de execução (importada em 2026-09-01). Cada task tem ID, épico, sprint, tipo, prioridade, estimativa e dependências (`Depende de`).
> Ver [`backend/USER_STORIES.md`](backend/USER_STORIES.md) para os critérios de aceite completos por épico.
> **Nota de correção**: na planilha original, as tasks do MVP2 usavam prefixos de dependência inconsistentes (`KB-xxx`, `RAG-xxx`, `CHK-xxx`, `MVP2-xxx`) que não existem como Task ID real — só existe `M2-xxx`. Normalizei todas para `M2-xxx` pelo número (ex.: `RAG-012` → `M2-012`), preservando a ordem lógica original. Confirme com o time se essa reconciliação bate com a intenção original antes de seguir cegamente a ordem.
> **Lacuna encontrada (2026-09-02)**: a planilha original não tinha nenhuma task de front para o atleta visualizar sua própria dieta/treino (só leitura) — apesar de `US-038`/RF-11 exigirem isso e o C4 do UML mostrar `Athlete -->|visualiza planos| SPA`. Adicionei `T-054` e `T-055` abaixo (fora da numeração/sprints originais) para cobrir isso. Confirme com o time se faz sentido antes de tratar como backlog oficial.
> **Análise PO + Nutrição Esportiva (2026-11-11)**: o fluxo de dietas hoje modela apenas um orçamento de 4 macros (sem refeições, alimentos, gramaturas, suplementos ou balanço energético visível). A análise completa, as regras de negócio e o contrato JSON v1 do plano alimentar estão em [`docs/nutricao-plano-alimentar.md`](docs/nutricao-plano-alimentar.md). Backlog gerado: `T-085`–`T-090` no [`backend/TASKS.md`](backend/TASKS.md) (GitHub #56–#61) e `T-091`–`T-095` no [`frontend/TASKS.md`](frontend/TASKS.md) (GitHub #62–#66).

> **Adendo Painel Admin (2026-11-26)**: escopo novo aprovado pelo PO — papel `ADMIN`, painel de
> coaches/atletas, onboarding de coach por convite, gestão de administradores e remoção do
> cadastro público de coach. Plano: [`docs/plans/painel-admin-coaches.md`](docs/plans/painel-admin-coaches.md).
> Backlog: `T-102`–`T-106` em [`backend/TASKS.md`](backend/TASKS.md), `T-107`–`T-110` em
> [`frontend/TASKS.md`](frontend/TASKS.md) e `T-111` abaixo. User Story: **US-043**.
> Épico no GitHub: **#214**.

## Fonte única de verdade para status

- **Status vivo (aberta/fechada, bloqueios, assignee, triagem):** **GitHub Issues** em `vinialeixo/procoach-app` (gerenciado via `gh`, ver [`docs/agents/issue-tracker.md`](docs/agents/issue-tracker.md)). PRs encerram tasks usando `Closes #<n>`.
- **Papel dos arquivos `TASKS.md` (`TASKS.md`, `backend/TASKS.md`, `frontend/TASKS.md`):** índice estruturado de roadmap (IDs `T-xxx`/`M2-xxx`, épicos, sprints, estimativas e dependências planejadas). Os checkboxes (`[ ]`/`[x]`) são apenas referência histórica — **não** precisam ser sincronizados manualmente a cada PR; em caso de divergência, o estado da issue no GitHub prevalece.

## Onde estão as tasks

O backlog é dividido por ambiente. Os IDs são globais e não foram renumerados.

| Arquivo | Escopo | Tasks |
|---|---|---|
| [`backend/TASKS.md`](backend/TASKS.md) | Núcleo Java, RAG (Python), infra, segurança, testes de regra de negócio | 94 |
| [`frontend/TASKS.md`](frontend/TASKS.md) | SPA: telas, design system, tooling | 32 |
| este arquivo | Transversais: estratégia de QA, E2E integrado, UAT | 8 |
| **TOTAL** | **Backlog completo (MVP + Adendo + MVP2 + Painel Admin)** | **134** |

Critério: a task entra em `frontend/` se o entregável é código da SPA (tasks "Front: ..." e setup do front). Entra aqui se só faz sentido com front e back juntos (E2E, UAT, plano de QA). O resto fica em `backend/`, inclusive testes de QA de regra de negócio e hardening.

---

# Tasks transversais

# MVP (v1.0)


## S1

| Status | Task ID | Épico | User Story | Task | Tipo | Prioridade | Estimativa (d) | Depende de |
|---|---|---|---|---|---|---|---|---|
| [ ] | **T-007** | E0 | Fundação | Definir plano de testes e estratégia de QA (DoD/CA) | QA | Must | 2 | — |

## S2

| Status | Task ID | Épico | User Story | Task | Tipo | Prioridade | Estimativa (d) | Depende de |
|---|---|---|---|---|---|---|---|---|
| [ ] | **T-023** | E1 | US-01/02/03 | Testes E2E gestão de atletas | QA | Must | 2 | T-022 |

## S6

| Status | Task ID | Épico | User Story | Task | Tipo | Prioridade | Estimativa (d) | Depende de |
|---|---|---|---|---|---|---|---|---|
| [ ] | **T-042** | - | MVP | Testes E2E integrados de todo o fluxo do MVP | QA | Must | 3 | T-041 |
| [ ] | **T-097** | - | MVP | QA: rodar o teste de integração Playwright (`frontend/athlete-access-and-invites.spec.ts`) no CI, com backend H2 + Vite; documentar a execução local e definir se vira required. *(QA 2026-11-12 — integração PR #121/#118, GitHub #123.)* | QA | Should | 1 | T-042 |
| [ ] | **T-045** | - | MVP | UAT / testes de aceite final | QA | Must | 2 | T-044 |

### Resumo por Sprint — MVP

| Sprint | Foco | Tasks | Estimativa Dev (dias) | QA/DevOps (dias) |
|---|---|---|---|---|
| S1 | Fundação + Segurança + Auditoria | 1 | 0 | 2 |
| S2 | Atletas + Auditoria | 1 | 0 | 2 |
| S6 | Integração + Hardening + UAT | 3 | 0 | 6 |
| TOTAL |  | 5 | 0 | 10 |


---

# MVP2 (v1.1 — Knowledge Base, RAG, Check-ins)


## S11

| Status | Task ID | Épico | User Story | Task | Tipo | Prioridade | Estimativa (d) | Depende de |
|---|---|---|---|---|---|---|---|---|
| [ ] | **M2-024** | - | MVP2 | Testes E2E integrados do fluxo IA + KB + check-ins | QA | Must | 3 | M2-023 |
| [ ] | **M2-026** | - | MVP2 | UAT / aceite final do MVP2 | QA | Must | 2 | M2-025 |

### Resumo por Sprint — MVP2

| Sprint | Foco | Tasks | Dev/Dev-Py (dias) | QA/DevOps (dias) |
|---|---|---|---|---|
| S11 | Integração + Hardening + UAT | 2 | 0 | 5 |
| TOTAL |  | 2 | 0 | 5 |

---

# Adendo — Painel Admin (2026-11-26)

> Tasks transversais do painel admin que só fazem sentido com front + back juntos.

| Status | Task ID | Épico | User Story | Task | Tipo | Prioridade | Estimativa (d) | Depende de |
|---|---|---|---|---|---|---|---|---|
| [x] | **T-111** | E9 | US-043 | QA/mocks do painel admin: mocks MSW com vários coaches e `coachId` no atleta, credencial admin, testes Vitest/Playwright e checklist de aceite da US-043. *(GitHub #224.)* | QA | Must | 2 | T-108, T-109, T-110 |

### Resumo do adendo — Painel Admin (QA)

| Foco | Tasks | QA (dias) |
|---|---|---|
| Mocks, testes e aceite | 1 | 2 |
| TOTAL | 1 | 2 |
