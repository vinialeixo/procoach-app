# Plano — Docker do backend ProCoach

> Diagnóstico e plano de evolução do uso de Docker no backend.
> Data: 2026-11-25 · Escopo: `backend/`, CI e documentação relacionada.

## 0. Status da execução

- **Decisão:** ambiente dev em **PaaS** (Render/Fly/Railway) → imagem OCI + config por env.
- **Aplicado:** Fases 1 e 2 (Dockerfile, `.dockerignore`, `compose.yaml` na raiz,
  datasource/actuator 12-factor, H2 movido para `test`, profile `local` só com segredo
  de dev, docs corrigidas).
- **Pendente:** Fase 3 (RabbitMQ/MinIO/pgvector real), Fase 4 (CI de imagem/scan/publicação
  em GHCR), e validação em CI do build Docker.

> As seções abaixo preservam o diagnóstico original e o plano; onde citam
> `application-postgres.yml`/`backend/docker-compose.yml`, considere o estado *antes*
> das mudanças aplicadas.


## 1. Situação atual (diagnóstico)

Hoje "Docker no backend" significa **apenas um banco de desenvolvimento**. Não existe
empacotamento da aplicação, nem stack executável em containers.

| Item | Estado | Evidência |
|---|---|---|
| Dockerfile do backend | **Não existe** | busca por `Dockerfile`/`*.dockerfile` no repo |
| `.dockerignore` | **Não existe** | idem |
| Compose com a aplicação | **Não existe** | `backend/docker-compose.yml` só tem `postgres` |
| RabbitMQ no compose | **Não existe** | `spring-boot-starter-amqp` no `pom.xml`, zero uso no código |
| MinIO/S3 no compose | **Não existe** | README cita "object storage", compose não tem |
| Extensão `vector` criada | **Não** | nenhuma migration com `CREATE EXTENSION vector` |
| Healthcheck da app | **Não** | `/actuator/health` cai em `anyRequest().authenticated()` |
| Imagem validada no CI | **Não** | `.github/workflows/ci.yml` só roda Maven/npm |
| Config externalizada | **Parcial** | credenciais/URL fixas em `application-postgres.yml` |
| `.env.example` do backend | **Não existe** | só `frontend/.env.example` |

### 1.1 O que está bom (preservar)

- Postgres 16 com `pgvector` no compose, com healthcheck e volume nomeado.
- Perfil `postgres` com `ddl-auto=validate` e Flyway como fonte do schema — correto.
- `PROCOACH_JWT_SECRET` sem default em `application.properties` (falha rápido sem segredo).
- Divisão de testes H2 (rápido) x Testcontainers (fiel ao Postgres) no CI.

### 1.2 Modelo mental alvo (local x teste x ambiente dev)

A confusão atual vem de **três usos de banco misturados em dois lugares**. O alvo:

| Uso | Banco | Como sobe | Config |
|---|---|---|---|
| **Teste de integração** | H2 em memória (rápido, sem Docker) | `./mvnw test -Dspring.profiles.active=h2` | `src/test/resources/application-h2.properties` |
| **Teste fiel** | Postgres via Testcontainers | `./mvnw test` | `TestcontainersConfiguration` |
| **Dev local** | Postgres do compose | `docker compose up -d` + `./mvnw spring-boot:run` | profile `postgres`, defaults de dev |
| **Ambiente dev** | Postgres gerenciado/container | imagem OCI + env vars | 100% variáveis de ambiente |

Regras dessa separação:

- **H2 nunca roda a aplicação localmente.** `h2` e `h2console` viram dependências de
  `test` (hoje estão em `runtime`/`compile` no `pom.xml`), e `application-local.yml`
  (H2 em `src/main/resources`) é removido.
- **Um único caminho para rodar local:** Postgres do compose + profile `postgres` como
  default de desenvolvimento (`spring.profiles.default=postgres`), para
  `./mvnw spring-boot:run` funcionar sem flag.
- **Ambiente dev não usa defaults de dev.** Nenhum segredo embutido no profile: tudo por
  env (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `PROCOACH_JWT_SECRET`).

### 1.3 Problemas encontrados

**P0 — bloqueiam "rodar o backend em Docker"**

1. **Não há imagem da aplicação.** `docker compose up -d` sobe um banco e nada mais.
2. **Config não é 12-factor.** `application-postgres.yml` fixa
   `jdbc:postgresql://localhost:5432/procoach` e usuário/senha. Dentro de um container
   `localhost` aponta para o próprio container; seria necessário sobrescrever tudo.
3. **Healthcheck inviável.** O Actuator está no classpath, mas `/actuator/health` exige JWT
   (`SecurityConfig`, `anyRequest().authenticated()`), então um `HEALTHCHECK` receberia 401.
   Também não há `management.endpoint.health.probes.enabled=true`.
4. **README enganoso.**
   - `backend/README.md:166` promete "broker, object storage" no compose — não existem.
   - README raiz manda `./mvnw spring-boot:run` sem profile e cita profile `h2`, que só
     existe em `src/test/resources`; sem profile o app sobe em H2 e o Flyway quebra
     (`Unknown data type: TIMESTAMPTZ`). O backend README já corrige isso, mas os dois
     documentos se contradizem.
5. **`pgvector` é decorativo.** A imagem é `pgvector/pgvector:pg16`, mas nenhuma migration
   roda `CREATE EXTENSION vector`; e os testes usam `postgres:16-alpine` puro. Ou seja, o
   vetor nunca é realmente exercitado em nenhum ambiente.

**P1 — segurança, confiabilidade e higiene**

6. **Credenciais e segredo de dev duplicados** em `docker-compose.yml`,
   `application-local.yml` e `application-postgres.yml`; sem `.env.example` do backend.
   Aceitável para dev, mas não escala e induz cópia para outros ambientes.
7. **`container_name: procoach-postgres`** impede escala e gera colisão entre worktrees
   (há 3 worktrees neste repo) e projetos.
8. **Porta 5432 fixa** colide com Postgres instalado na máquina; sem parametrização.
9. **Compose sem `name:`**, sem `restart`, sem `depends_on: service_healthy`, sem
   `env_file`, sem rede explícita e sem separação por `profiles`.
10. **Imagem não pinada.** `pgvector/pgvector:pg16` é uma tag flutuante de minor; builds não
    são reproduzíveis.
11. **AMQP declarado e não usado.** Adiciona superfície e tempo de startup sem função hoje
    (MVP2). Deve ficar atrás de `profiles` no compose e de config condicional, ou ser
    removido até existir consumo real.
12. **Sem `.gitignore` na raiz** — um `.env` criado na raiz não é ignorado por padrão.

**P2 — pipeline e operação**

13. **CI não constrói a imagem nem valida o compose** (`docker compose config`,
    `docker build`, scan de vulnerabilidades, smoke test do container).
14. **Sem imagem publicada/versionada** (GHCR + tags `sha`/`semver`), sem SBOM/provenance.
15. **Sem graceful shutdown/config de container**: `server.shutdown=graceful`, limites de
    memória do JVM (`MaxRAMPercentage`), timezone/locale, usuário não-root.
16. **Sem observabilidade de container**: sem endpoint de liveness/readiness, sem
    `management.endpoints.web.exposure.include`, sem log estruturado.

## 2. Plano por fases

### Fase 0 — Decisões (0,5 dia)

- **Um compose canônico na raiz** (`compose.yaml`), com `backend/docker-compose.yml`
  removido/convertido em include, para acabar com a ambiguidade de "de onde eu subo isso".
- **Dev local:** compose sobe Postgres (+ app opcional via profile). O fluxo `mvnw` com
  `SPRING_PROFILES_ACTIVE=postgres` continua suportado.
- **Produção:** imagem OCI única (`ghcr.io/<org>/procoach-backend`), config 100% por env.
- **pgvector:** adotar a imagem `pgvector/pgvector:pg16` **também nos testes** e criar a
  extensão via migration (`V0xx__enable_pgvector.sql`) quando o RAG chegar. Até lá, remover
  a promessa de "pgvector pronto" da doc ou criar a extensão já (custo zero).

### Fase 1 — Empacotar a aplicação (1 dia) — **P0**

Entregáveis:

1. `backend/Dockerfile` multi-stage:
   - build: `eclipse-temurin:21-jdk`, Maven wrapper, cache de dependências;
   - runtime: `eclipse-temurin:21-jre`, usuário não-root, layered jar, `JAVA_OPTS`.
2. `backend/.dockerignore` (`target`, `.git`, `.idea`, `*.log`, `.env*`, `src/test` quando
   fizer sentido).
3. `compose.yaml` na raiz com serviço `api` + `postgres` + healthchecks + `depends_on`.
4. Smoke test manual: `docker compose up --build`, migrations aplicadas, `GET /actuator/health`
   respondendo 200.

Esboço do Dockerfile:

```dockerfile
# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -ntp dependency:go-offline
COPY src ./src
RUN ./mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --destination /app/extracted
COPY --from=build --chown=app:app /app/extracted/ /app/
USER app
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

> Observação: com layered jar o `COPY` final deve copiar as camadas
> (`dependencies`, `spring-boot-loader`, `snapshot-dependencies`, `application`) e o
> `ENTRYPOINT` usa `org.springframework.boot.loader.launch.JarLauncher`.

### Fase 2 — Configuração 12-factor + health (1 dia) — **P0**

1. `application-postgres.yml` passa a ler env com defaults de dev:

```yaml
spring:
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5432/procoach}
    username: ${DB_USER:procoach}
    password: ${DB_PASSWORD:procoach}
```

2. `application.properties`:
```properties
server.shutdown=graceful
management.endpoints.web.exposure.include=health,info
management.endpoint.health.probes.enabled=true
management.endpoint.health.show-details=when-authorized
```
3. `SecurityConfig`: liberar `GET /actuator/health/**` (só os probes; o resto continua
   autenticado).
4. Healthcheck do compose usando **liveness** (`/actuator/health/liveness`), não readiness,
   para não reiniciar o app quando o banco oscilar.
5. **Separar de vez local x teste x dev:**
   - mover `h2` e `spring-boot-h2console` para `<scope>test</scope>` no `pom.xml`;
   - remover `src/main/resources/application-local.yml` (H2 de aplicação);
   - declarar `spring.profiles.default=postgres` em `application.properties`;
   - remover o JWT secret embutido de `application-postgres.yml` e fornecê-lo por env
     (`PROCOACH_JWT_SECRET`), com um `.env` local (ignorado pelo git) e `.env.example`.
6. **Ambiente dev (antes do primeiro deploy):** como o dev não tem Docker Compose garantido,
   entregar a imagem com Fase 1 + config por env e validar com:
   `docker run --env-file .env.dev -p 8080:8080 <imagem>` contra o Postgres do ambiente.
   Se o alvo for PaaS (Render/Fly/Railway), o mesmo `Dockerfile` serve; se for VM,
   o compose da Fase 1 já cobre.

### Fase 3 — Infra MVP2 no compose (1–2 dias) — **P1/P2**

Serviços atrás de `profiles` para não pesar o dev diário:

```yaml
services:
  postgres:   { ... , profiles: ["", "full"] }   # sempre
  api:        { ..., profiles: ["app"] }
  rabbitmq:   { image: rabbitmq:4-management-alpine, profiles: ["mq", "full"] }
  minio:      { image: minio/minio, profiles: ["storage", "full"] }
```

- `rabbitmq` só quando o módulo de eventos assíncronos/RAG existir; até lá, avaliar remover
  o starter AMQP do `pom.xml`.
- `minio` alinhado ao `S3_ENDPOINT` documentado.
- Criar `Vxxx__enable_pgvector.sql` quando o schema do RAG entrar; trocar Testcontainers
  para `pgvector/pgvector:pg16`.

### Fase 4 — CI/CD (1–2 dias) — **P2**

1. Job `backend-image` no `ci.yml`:
   - `docker build` com cache BuildKit (`type=gha`);
   - `docker compose config -q` (valida compose);
   - scan (`trivy image --exit-code 1 --severity HIGH,CRITICAL` ou `docker scout`);
   - smoke test: subir Postgres + imagem, esperar `/actuator/health/readiness`, rodar um
     `GET` autenticado simples.
2. Publicação em GHCR apenas em `main`/tags: `sha-<short>`, `latest`, `vX.Y.Z`, com
   `provenance: true` e SBOM.
3. Dependabot para `docker` ecosystem (já existe para Maven/npm — conferir
   `.github/dependabot.yml`).

### Fase 5 — DX e documentação (0,5 dia)

1. Consolidar os dois READMEs: um único caminho "subir infra", um único "rodar API".
2. `.env.example` na raiz/backend com todas as variáveis (`DB_*`, `PROCOACH_JWT_SECRET`,
   `SPRING_PROFILES_ACTIVE`, `RABBITMQ_*`, `S3_*`).
3. `.gitignore` na raiz com `.env`, `.env.*` (exceto `.example`).
4. Makefile/tasks: `make up`, `make up-full`, `make logs`, `make down`.
5. Remover `container_name` e parametrizar portas (`${POSTGRES_PORT:-5432}`).
6. `restart: unless-stopped` nos serviços de infra.

## 3. Estrutura-alvo

```
procoach-app/
├── compose.yaml                 # canônico: postgres (+ api, rabbitmq, minio por profile)
├── compose.override.yaml        # opcional, local (portas, bind mounts)
├── .env.example
├── .gitignore
└── backend/
    ├── Dockerfile
    ├── .dockerignore
    └── src/main/resources/
        ├── application.properties       # defaults seguros + actuator + profiles.default
        └── application-postgres.yml     # env-driven, sem segredo embutido
```

`src/test/resources/application-h2.properties` permanece como está: H2 é exclusivamente
ferramenta de teste.

## 4. Critérios de aceite

- [ ] `docker compose config -q` passa na raiz.
- [ ] `docker compose up --build -d` sobe API + Postgres; `docker compose ps` mostra ambos
      `healthy`.
- [ ] `curl http://localhost:8080/actuator/health/readiness` → `{"status":"UP"}`.
- [ ] Flyway aplica V100–V807 no primeiro boot do container.
- [ ] Container roda como usuário não-root (`docker exec ... id`).
- [ ] Nenhuma credencial/URL de banco hardcoded obrigatória: tudo sobrescrevível por env.
- [ ] `docker compose --profile full up -d` sobe RabbitMQ/MinIO (quando Fase 3 concluída).
- [ ] CI constrói a imagem, escaneia e faz smoke test em PR.
- [ ] READMEs sem instruções conflitantes; `.env.example` presente.
- [ ] Build reproduzível (imagens pinadas; sem tag flutuante).

## 5. Riscos e mitigação

| Risco | Mitigação |
|---|---|
| Imagem grande/lenta | layered jar + cache BuildKit + `.dockerignore` |
| `localhost` no datasource | env `DB_URL` no compose (`postgres:5432`) + teste de smoke |
| Healthcheck derrubando app | usar liveness para restart e readiness para tráfego |
| pgvector divergente entre teste e dev | mesma imagem nos dois; migration de extensão |
| Worktrees colidindo | remover `container_name`, usar `name:` por projeto e portas por env |
| Segredo vazando | `.env` ignorado, `.env.example`, segredo obrigatório sem default |

## 6. Ordem de execução sugerida

1. Fase 1 + Fase 2 (juntas entregam "backend roda em Docker"). 
2. Fase 5 (docs/DX) imediatamente depois, para não perpetuar README errado.
3. Fase 3 quando o épico de RAG/mensageria começar.
4. Fase 4 em seguida, antes do primeiro deploy compartilhado.
