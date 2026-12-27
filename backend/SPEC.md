# ProCoach — Especificação (SPEC)

> Plataforma **coach-led** baseada em evidências para profissionais de fisiculturismo.
> Alta rastreabilidade e auditabilidade. Núcleo em Java 21 + Spring Boot 4.1.2 + Spring Modulith 2.1.2; RAG read-only em Python (planejado para MVP2).

---

## 1. Visão Geral

ProCoach é um SaaS B2B onde o **coach é o cliente (tenant)**. Ele gerencia atletas, monta
avaliações, dietas versionadas e planos de treino, e valida decisões com um assistente de IA (RAG)
que é **apenas consultivo e read-only**.

### Princípios inegociáveis
- A plataforma **não substitui o coach**.
- A **decisão final sempre pertence ao coach**.
- **Alterações nunca são sobrescritas** — versionamento + auditoria imutável.

---

## 2. Personas

| Persona | Papel | Descrição |
|---|---|---|
| Coach | `COACH` | Cliente da plataforma. Autor de dietas/treinos, gerencia atletas, valida com RAG. |
| Atleta | `ATHLETE` | Recebe planos, envia check-ins (MVP2), visualiza apenas os próprios dados. |

---

## 3. Requisitos Funcionais (RF)

| ID | Requisito |
|---|---|
| RF-01 | Coach/Admin autentica com e-mail/senha; atleta autentica após aceitar convite de uso único (7 dias). MFA/TOTP está desligado por decisão de 2026-11-03 (flag `procoach.security.mfa.enabled`, padrão `false`); a reintrodução é decisão futura, condicionada às pendências de segurança da T-059. |
| RF-02 | Coach adiciona e remove atletas (soft-delete) e gerencia o acesso/credencial do atleta por convite de uso único (`POST /api/v1/auth/invites`, listagem, reenvio e revogação). |
| RF-03 | Coach cria avaliação física; sistema calcula IMC, TMB e TDEE automaticamente. |
| RF-04 | Coach monta dieta com refeições e macros. |
| RF-05 | Dieta passa por workflow de aprovação; cada alteração gera nova versão. |
| RF-06 | Coach valida dieta/treino consultando o RAG (evidências + citações), sem obrigatoriedade. |
| RF-07 | Coach monta plano de treino com periodização, séries, reps e carga. |
| RF-08 | Treino é versionado; alterações nunca sobrescrevem versões anteriores. |
| RF-09 | Biblioteca de exercícios reutilizável referenciada nos treinos. |
| RF-10 | Toda ação relevante é registrada no AuditLog (autor, ação, entidade, timestamp). |
| RF-11 | Atleta só acessa os próprios dados (RBAC). |
| RF-12 | (MVP2) Atleta envia check-ins; IA faz análise comparativa. |
| RF-13 | (MVP2) Base de conhecimento científica versionada, com ingestão de PDFs. |

---

## 4. Requisitos Não Funcionais (RNF)

| ID | Requisito |
|---|---|
| RNF-01 | Auditabilidade total: AuditLog append-only, imutável. |
| RNF-02 | Rastreabilidade: versionamento de agregados críticos (Diet, TrainingPlan, Assessment). |
| RNF-03 | Segurança: RBAC; isolamento multi-tenant por coach. MFA fica para decisão futura (ver RF-01). |
| RNF-04 | RAG stateless e read-only — nunca escreve no domínio. |
| RNF-05 | Arquitetura modular (Spring Modulith) com boundaries verificáveis. |
| RNF-06 | Testes automatizados com Testcontainers para persistência/auditoria. |
| RNF-07 | Observabilidade: Actuator (health, métricas). |
| RNF-08 | Migrações versionadas (Flyway). |

---

## 5. Modelo de Domínio (resumo)

| Agregado | Módulo | Chaves de referência | Observação |
|---|---|---|---|
| Coach | `coach` | userId | Cliente/tenant; autor de dietas/treinos/avaliações |
| Athlete | `athlete` | coachId | Gerenciado pelo coach; soft-delete |
| Assessment | `assessment` | coachId, athleteId | Imutável; cálculos automáticos |
| Diet | `nutrition` | coachId, athleteId | Versionada; workflow de aprovação |
| TrainingPlan | `training` | coachId, athleteId | Versionado; periodização |
| Exercise | `library` | — | Catálogo reutilizável |
| AthleteInvite | `security` | athleteId, coachId | Convite de uso único (TTL 7 dias, token salvo como hash SHA-256); gera vínculo `users.athlete_id` no aceite |
| CoachInvite | `security` | coachId | Convite de uso único (TTL 7 dias, token salvo como hash SHA-256) emitido pelo Admin |
| AuditLog | `audit` | author (=coach/admin/atleta) | Append-only; rastreia todas as ações |

Referências entre agregados são feitas por **ID** (DDD), não por objeto aninhado.

---

## 6. Regras de Negócio (RN)

- **RN-01** — Apenas o coach dono (coachId) pode alterar atletas, dietas e treinos.
- **RN-02** — Cada aprovação/alteração de Diet/TrainingPlan cria uma **nova versão**; versões anteriores permanecem consultáveis.
- **RN-03** — O RAG apenas retorna sugestões e citações; a gravação da decisão é feita pelo núcleo (coach).
- **RN-04** — Exclusão de atleta é **lógica** (soft-delete), preservando histórico.
- **RN-05** — Toda operação de escrita registra evento no AuditLog.

---

## 7. Contratos de API (REST — estado real do código)

> **Prefixos atuais:** a maior parte da API já usa `/api/v1/**`, porém os módulos `training` (`/api/training/**`) e `library` (`/api/library/**`) ainda não foram migrados para `/api/v1/**` (ver issue **#46**). O frontend hoje mantém um override de `baseURL` em `frontend/src/lib/training.ts`.

### 7.1 Autenticação, Credenciais e Convites (`security`)

| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| POST | `/api/v1/auth/login` | Público (rate-limit) | Login por e-mail e senha (etapa de MFA só com a flag ligada) |
| POST | `/api/v1/auth/refresh` | Público | Rotaciona refresh token |
| POST | `/api/v1/auth/logout` | Público | Encerra sessão / invalida refresh token |
| POST | `/api/v1/auth/forgot-password` | Público | Solicita redefinição de senha |
| POST | `/api/v1/auth/reset-password` | Público | Redefine senha via token |
| POST | `/api/v1/auth/invites` | `ROLE_COACH` | Emite convite de uso único (TTL 7 dias, token em hash SHA-256) para atleta da carteira; revoga convites pendentes anteriores. Retorna `token`, `invitePath` (`/convite/{token}`), `emailSent` e `expiresAt` |
| GET | `/api/v1/auth/invites/{token}` | Público (rate-limit) | Preview do convite (nome do atleta, e-mail, expiração); `404` genérico se inexistente, expirado, revogado ou já usado |
| POST | `/api/v1/auth/invites/{token}/accept` | Público (rate-limit) | Consome o convite com lock pessimista (`findByTokenHashForUpdate`), cria credencial vinculada a `users.athlete_id` e devolve tokens (auto-login) |
| GET | `/api/v1/athletes/{athleteId}/invites` | `ROLE_COACH` | Lista histórico de convites do atleta (`PENDING`, `ACCEPTED`, `REVOKED`, `EXPIRED`) sem expor o token |
| POST | `/api/v1/athletes/{athleteId}/invites/resend` | `ROLE_COACH` | Revoga convite anterior e emite novo link de uso único (7 dias) para o mesmo e-mail |
| POST | `/api/v1/athletes/{athleteId}/invites/{inviteId}/revoke` | `ROLE_COACH` | Revoga convite pendente (`409` se já aceito/revogado/expirado) |
| GET | `/api/v1/auth/coach-invites/{token}` | Público (rate-limit) | Preview do convite de coach emitido pelo Admin |
| POST | `/api/v1/auth/coach-invites/{token}/accept` | Público (rate-limit) | Define senha do coach, consome convite e abre sessão (auto-login) |

**Regras do fluxo de convite do atleta (T-081):**
- Token aleatório de 32 bytes (`Base64URL`), persistido **apenas** como hash `SHA-256`; nunca é recuperável após a criação.
- Validade padrão: **7 dias** (`AthleteInviteService.TTL = Duration.ofDays(7)`).
- Duplicidade: `409 Conflict` se o atleta já possuir credencial (`users.athlete_id`) ou se o e-mail já estiver cadastrado em `users`.
- Concorrência: aceite usa lock de linha (`findByTokenHashForUpdate`), impedindo criação dupla de credencial.
- Isolamento (anti-IDOR): `404` se o atleta não pertencer ao coach autenticado.
- Auditoria append-only: eventos `ATHLETE_INVITED`, `ATHLETE_INVITE_RESENT`, `ATHLETE_INVITE_REVOKED` e `ATHLETE_INVITE_ACCEPTED`.
- Fallback de e-mail: falha de SMTP não cancela o convite (`emailSent=false` sinaliza para o coach repassar o link manualmente).

### 7.2 Atletas, Avaliações, Nutrição e Auditoria (`/api/v1`)

| Método | Rota | Descrição |
|---|---|---|
| POST | `/api/v1/athletes` | Adicionar atleta |
| PATCH | `/api/v1/athletes/{id}` | Atualizar dados do atleta (com audit diff) |
| DELETE | `/api/v1/athletes/{id}` | Remover atleta (soft-delete) |
| POST | `/api/v1/athletes/{id}/assessments` | Criar avaliação física |
| POST | `/api/v1/athletes/{id}/diets` | Criar/nova versão de dieta |
| POST | `/api/v1/diets/{id}/approve` | Aprovar dieta |
| POST | `/api/v1/advisory/validate` | (MVP2) Validar dieta/treino com RAG |
| GET | `/api/v1/audit` | Consultar trilha de auditoria |

### 7.3 Treinamento e Biblioteca (pendente migração para `/api/v1` — issue #46)

> Os endpoints abaixo refletem os controllers reais hoje. Ao concluir a issue **#46**, migrar para `/api/v1/training/**` e `/api/v1/library/**` e remover o override de `baseURL` em `frontend/src/lib/training.ts`.

| Método | Rota atual | Controller | Descrição |
|---|---|---|---|
| POST / GET | `/api/training/periodizations`, `/{id}`, `/athlete/{athleteId}` | `PeriodizationController` | Criar e consultar periodizações |
| PUT | `/api/training/periodizations/{id}/schedule` | `PeriodizationController` | Atualizar cronograma/split da periodização |
| POST / GET / DELETE | `/api/training/plans`, `/{id}`, `/athlete/{athleteId}`, `/athlete/{athleteId}/latest` | `TrainingPlanController` | CRUD/consulta de planos de treino (soft-delete) |
| POST | `/api/training/plans/{id}/versions` | `TrainingPlanController` | Criar nova versão encadeada do plano |
| POST | `/api/training/plans/{id}/transition` | `TrainingPlanController` | Transição de status do plano |
| POST | `/api/training/plans/{id}/generate-weeks` | `TrainingPlanController` | Gerar semanas/sessões a partir do split |
| GET | `/api/training/plans/{id}/weekly-volume` | `TrainingPlanController` | Consultar volume semanal |
| POST / GET / DELETE | `/api/training/trainings`, `/{id}`, `/periodization/{periodizationId}`, `/athlete/{athleteId}` | `TrainingController` | Criar, consultar e remover sessões de treino |
| POST / PUT / DELETE | `/api/training/trainings/{id}/exercises`, `/reorder`, `/{prescriptionId}` | `TrainingController` | Prescrever, reordenar, editar e remover exercícios |
| POST / DELETE | `/api/training/trainings/{id}/activity-blocks`, `/{blockId}` | `TrainingController` | Gerenciar blocos de cardio/atividade |
| POST | `/api/training/trainings/{id}/transition` | `TrainingController` | Transição de status da sessão |
| POST / GET / PUT / DELETE | `/api/library/exercises`, `/{id}` | `ExerciseController` | Catálogo da biblioteca de exercícios |

Comunicação atual do núcleo: **REST/JSON** (`/api/v1`, e temporariamente `/api/training`, `/api/library` até #46).
Comunicação Core ↔ RAG: **gRPC read-only** (planejada para o MVP2; no MVP1 ainda não há serviço RAG ativo).

---

## 8. Stack

- **Atual (MVP):** Java 21, Spring Boot 4.1.2, Spring Modulith 2.1.2, Spring Data JPA / Hibernate, Flyway, Spring Security + OAuth2 Resource Server (JWT HMAC SHA-256; RBAC; MFA desligado por flag), Spring Mail, PostgreSQL 16 (`pgvector/pgvector:pg16`) / H2 (perfil `h2`), SpringDoc OpenAPI (desabilitado fora de `local`/`dev`), Testcontainers, API REST.
- **Planejado (MVP2):** Object Storage S3 (MinIO/AWS), Python + LlamaIndex + LlamaParse (RAG) e comunicação Core ↔ RAG via gRPC read-only.

---

## 9. Escopo por Release

- **MVP (v1.0)** — Fundação, security, audit, coach, athlete, assessment, nutrition, training, library. Web-first, sem IA.
- **MVP2 (v1.1)** — Knowledge Base, RAG/IA (validação com citações), check-ins.
- **Pós-MVP2** — App mobile, analytics avançado, expansão de nicho.

---

## 10. Critérios de Aceite (globais)

- Nenhuma alteração sobrescreve dados: sempre nova versão.
- Toda ação de escrita gera registro auditável.
- Atleta nunca acessa dados de outro atleta/coach.
- RAG não possui permissão de escrita no domínio.
