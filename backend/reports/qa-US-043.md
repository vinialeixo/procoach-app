# QA independente — US-043 (Painel Admin, T-102 a T-106) + Nota de Contrato PR #247 / T-113

- **Branch:** `main` (commit `dd29a79`)
- **Escopo:** US-043 (E9 — Painel Admin: T-102, T-103, T-104, T-105, T-106) + validação de contrato backend para PR #247 / T-113 (`intensityValue: null` em prescrição de exercício).
- **Arquivo de teste criado (somente teste):** `backend/src/test/java/com/fitness/procoach/admin/QA_US043_AdminAcceptanceTest.java`
- **Infra:** JUnit 5 + MockMvc + H2 em memória (`-Dspring.profiles.active=h2`, sem Docker/Testcontainers disponível no ambiente; Java 21 com `-javaagent:byte-buddy-agent-1.18.17.jar` para evitar travamento de self-attach do Mockito).
- **Data:** 2026-12-15

## Veredito

**PASS (após correção e reteste dos 4 bugs em 2026-12-15)** — Na rodada inicial foram encontrados 4 bugs reais (15/19 passando, 4 falhando), incluindo 2 críticos de segurança no ciclo de vida de convites. Após a correção em `CoachInviteService`, `AdminCoachService`, `AdminAccountService` e `UserRepository`, **todos os 19/19 testes de `QA_US043_AdminAcceptanceTest` e 50/50 da suíte combinada (admin + security + `ModulithArchitectureTest`) passaram**.

## Evidências

### 1. Suíte completa baseline do backend (saúde atual)

Comando:
`cd backend; .\mvnw.cmd -B -ntp test "-Dspring.profiles.active=h2" "-DargLine=-javaagent:C:/Users/vi_al/.m2/repository/net/bytebuddy/byte-buddy-agent/1.18.17/byte-buddy-agent-1.18.17.jar"`

Resultado: **`Tests run: 622, Failures: 0, Errors: 16, Skipped: 4`**
- **`ModulithArchitectureTest`:** **PASS** (`Tests run: 1, Failures: 0, Errors: 0`, 8.058 s).
- **Failures:** `0` em todos os 602 testes efetivamente executados (incluindo todas as suítes existentes de `admin/` e `security/`).
- **Errors (16 — restrição de ambiente):** exclusivamente `IO Unable to establish loopback connection` em `FcmPushGatewayTest` (5) e `QA_T076_FcmPushAcceptanceTest` (11), que sobem servidor HTTP local em loopback (bloqueado pelo sandbox). Não indica regressão de código.
- **Skipped (4 — esperado sob H2):** 3 em `T096AthleteEmailAcceptanceTest` (migração/Flyway PostgreSQL) e 1 em `FoodCatalogIntegrationTest`.

### 2. Novos testes independentes de QA (`QA_US043_AdminAcceptanceTest`)

Comando:
`cd backend; .\mvnw.cmd -B -ntp test "-Dspring.profiles.active=h2" "-Dtest=QA_US043_AdminAcceptanceTest" "-DargLine=-javaagent:C:/Users/vi_al/.m2/repository/net/bytebuddy/byte-buddy-agent/1.18.17/byte-buddy-agent-1.18.17.jar"`

Resultado (rodada inicial): **`Tests run: 19, Failures: 4, Errors: 0, Skipped: 0`** (15 passam, 4 falham por bugs reais no código de produção).

Resultado (reteste pós-correção — 2026-12-15):
`cd backend; .\mvnw.cmd -B -ntp test "-Dspring.profiles.active=h2" "-Dtest=QA_US043_AdminAcceptanceTest,AdminCoachControllerTest,AdminCoachLifecycleControllerTest,AdminAccountControllerTest,AdminAccessTest,CoachInviteControllerTest,ModulithArchitectureTest"`
→ **`Tests run: 50, Failures: 0, Errors: 0, Skipped: 0`** (`QA_US043_AdminAcceptanceTest`: **19/19 PASS**, `ModulithArchitectureTest`: **1/1 PASS**).

### Testes que PASSam (cobertura dos critérios da US-043)

Critérios 1, 2 e 10 — RBAC, isolamento e convite-only:
- `endpointsAdminExigemAutenticacaoRetornando401SemToken` — `401` sem token em todos os endpoints `/api/v1/admin/**`.
- `coachEAtletaSaoBloqueadosCom403EmTodasAsEscritasAdmin` — `ROLE_COACH` e `ROLE_ATHLETE` recebem `403` em criação de coach, troca de status, reenvio/revogação de convite, troca da própria senha e reset de outro admin.
- `adminNaoAcessaEndpointsClinicosOuDeCoachAtleta` — `ROLE_ADMIN` recebe `403` em `/api/v1/athletes`, `/api/v1/assessments`, `/api/v1/diets` e `/api/training/plans/athlete/{athleteId}`.
- `cadastroPublicoDeCoachNaoExisteParaUsuarioAnonimo` — `POST /api/v1/auth/register` anônimo não cria conta (`401`/`404`).

Critério 9 — Auditoria (escritas auditadas; leituras não):
- `leiturasAdministrativasNaoGeramAuditLog` — `GET /summary`, `/coaches`, `/coaches/{id}`, `/coaches/{id}/athletes` e `/admins` geram exatamente `0` novos registros em `AuditLog`.
- `camposForjadosNoBodySaoIgnoradosEAtorDoAuditLogEhSubDoJwt` — `coachId` e `actorId` forjados no payload são ignorados; `AuditLog.actorId` usa sempre o `sub` do JWT.

Critérios 4 e 5 — Convite e validações de entrada:
- `criarCoachComEmailDuplicadoEmOutraCaixaRetorna409` — dedupe case-insensitive (`EMAIL_ALREADY_REGISTERED`, 409).
- `criarCoachComCamposObrigatoriosAusentesOuInvalidosRetorna400` — nome em branco e e-mail inválido retornam `400`.
- `reenvioERevogacaoAposAceiteDoConviteRetornam409` — após aceite, reenvio e revogação retornam `409 INVITE_NOT_PENDING`.

Critérios 6 e 7 — Ciclo de vida, motivo obrigatório, soft-delete e sessão:
- `suspenderEArquivarExigemMotivoObrigatorio` — motivo em branco ou omitido para `SUSPENDED`/`CANCELLED` retorna `400`.
- `arquivarCoachComApenasAtletasPausadosFinalizadosOuRemovidosEhPermitidoESoftDeletePreservaRegistro` — atletas `PAUSED`, `FINISHED` e soft-deleted não bloqueiam o arquivamento; registro do coach permanece persistido com `CANCELLED` (soft-delete real).
- `coachSuspensoEArquivadoViaHttpNaoLogamNemRenovamToken` — após suspender ou arquivar via HTTP, tanto `/api/v1/auth/login` quanto `/api/v1/auth/refresh` retornam `401`.
- `transicoesInvalidasDeStatusRetornam409` — `ACTIVE -> ACTIVE` e `SUSPENDED -> SUSPENDED` retornam `409 INVALID_COACH_STATUS_TRANSITION`.

Critério 8 — Gestão de admins:
- `resetDeSenhaDeUsuarioNaoAdminRetorna404ENaoAlteraCredencialDoCoach` — `PUT /api/v1/admin/admins/{coachUserId}/password` retorna `404 ADMIN_NOT_FOUND` sem alterar a senha do coach.
- `resetDeSenhaDeOutroAdminRejeitaSenhaPadraoProcoach` — reset para `"procoach"` retorna `400 INVALID_PASSWORD`.

## Bugs / riscos encontrados

### Bugs confirmados (corrigidos e validados no reteste — 19/19 PASS)

1. **[CRÍTICO — Segurança] Coach `SUSPENDED` consegue aceitar convite pendente e obter sessão JWT ativa.**
   - Teste: `coachSuspensoNaoPodeAceitarConvitePendenteEObtterSessao` → esperado status diferente de `200`, obtido **`200 OK`** com `accessToken` e `refreshToken` válidos.
   - Causa: `AdminCoachService.changeStatus` (`AdminCoachService.java:172-212`) não revoga convites pendentes ao suspender o coach, e `CoachInviteService.accept` (`CoachInviteService.java:160-178`) não verifica se o status do coach é `ACTIVE` antes de chamar `user.enable()` e `authService.issueSession(user)`.

2. **[CRÍTICO — Segurança] Coach `CANCELLED` (arquivado / soft-delete) consegue aceitar convite pendente e obter sessão JWT ativa.**
   - Teste: `coachArquivadoNaoPodeAceitarConvitePendenteEObtterSessao` → esperado status diferente de `200`, obtido **`200 OK`** com sessão ativa e `User` habilitado.
   - Causa: mesma acima — arquivar (`CANCELLED`) não revoga convites em aberto e `CoachInviteService.accept` não bloqueia coach arquivado. Viola diretamente os critérios 6 e 7 da US-043.

3. **[MÉDIO — Integridade] Admin consegue reenviar convite para coach arquivado (`CANCELLED`).**
   - Teste: `naoPermiteReenviarConviteParaCoachArquivado` → esperado `404` ou `409`, obtido **`201 Created`** com novo token de convite válido.
   - Causa: `AdminCoachService.resendInvite` (`AdminCoachService.java:145-153`) chama `coaches.requireSummaryById(coachId)` sem bloquear `CoachStatus.CANCELLED` (nem `SUSPENDED`). Combinado ao bug #2, permite reemitir e aceitar convite de um coach arquivado.

4. **[BAIXO/MÉDIO — Dedupe] Criação de admin valida `username` de forma case-sensitive.**
   - Teste: `criarAdminComUsernameDuplicadoEmOutraCaixaRetorna409` → criado `qa-admin-case-...` e em seguida `QA-ADMIN-CASE-...`: esperado `409 USERNAME_IN_USE`, obtido **`201 Created`**.
   - Causa: `AdminAccountService.createAdmin` (`AdminAccountService.java:103`) usa `users.findByUsername(cleanUsername)` (exato), diferente do e-mail que usa `users.existsByEmailIgnoreCase(cleanEmail)`.

### Riscos / observações adicionais (sem teste falhando)

- **`mustChangePassword=true` não bloqueia endpoints `/api/v1/admin/**` no backend:** o token do admin default (`admin`/`procoach`) com `mustChangePassword=true` consegue chamar qualquer endpoint de leitura/escrita em `/api/v1/admin/**` diretamente via HTTP. A obrigatoriedade de troca no primeiro login depende hoje apenas do redirect do frontend.
- **`resetPassword` de outro admin limpa `mustChangePassword`:** `AdminAccountService.resetPassword` (`AdminAccountService.java:150`) chama `target.changePassword(...)`, que define `mustChangePassword = false` em vez de forçar troca no próximo login do admin resetado.
- **`inviteExpiresAt` sempre `null`:** `AdminCoachService.list` (linha 93) e `detail` (linha 114) passam `null` fixo para `inviteExpiresAt`.
- **Migração `V810` não validada em PostgreSQL real nesta execução:** por usar perfil H2 (`spring.flyway.enabled=false`), a compatibilidade SQL da migration `V810` deve continuar coberta no CI com Testcontainers.

---

## Nota de contrato — PR #247 e T-113 (`intensityValue: null` em prescrição de exercício)

Verificação direta nas classes de produção do módulo `training` confirma que **a API atual do backend NÃO aceita `intensityValue: null` no `PUT` de prescrição de exercício**:

1. **DTO HTTP (`UpdateExercisePrescriptionRequest.java:24-25`):**
   - `@NotNull(message = "intensityValue é obrigatório") BigDecimal intensityValue`
   - Enviar `"intensityValue": null` é **rejeitado imediatamente com `400 Bad Request`** pela Bean Validation.
2. **Domínio (`ExercisePrescription.java:43,45,64-70`):**
   - `this.intensityValue = requirePositive(intensityValue, "intensityValue");`
   - `requirePositive` faz `Objects.requireNonNull(...)` e exige `value.signum() > 0` (rejeita `null` e `0`, inclusive `RIR = 0`; o mesmo ocorre para `load`, que rejeita `0` para exercícios de peso corporal).
3. **Diff / Auditoria / Notificação (`PrescriptionChanges.java:48-51`):**
   - `if (before.getIntensityValue().compareTo(after.getIntensityValue()) != 0)`
   - **Lançaria `NullPointerException`** caso `before` ou `after` possuísse `intensityValue == null` (mesmo risco em `load` na linha 41).
4. **Persistência JPA (`ExercisePrescriptionJpaEntity.java:50-51`):**
   - `@Column(name = "intensity_value", nullable = false, precision = 10, scale = 2)`
   - Coluna marcada como `NOT NULL` no mapeamento JPA (e schema de banco).

**Impacto para a PR #247 e T-113:** enquanto a **T-113** (GitHub #255) não for implementada no backend (removendo `@NotNull`, flexibilizando `ExercisePrescription` para `load >= 0`, `intensityValue` opcional e `RIR = 0`, tratando `null` em `PrescriptionChanges` e tornando a coluna anulável via migration), qualquer chamada do frontend enviando `intensityValue: null` no `PUT` de prescrição falhará com `400 Bad Request`.
