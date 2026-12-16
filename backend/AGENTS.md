# AGENTS.md — Backend (ProCoach)

> Regras globais do projeto, invariantes de domínio e fonte de verdade de tasks ficam em [`../AGENTS.md`](../AGENTS.md).
> Fontes de referência do backend: [`SPEC.md`](SPEC.md), [`USER_STORIES.md`](USER_STORIES.md), [`ProCoach_System_Design_UML.md`](ProCoach_System_Design_UML.md) e [`TASKS.md`](TASKS.md).

## Stack do Backend (`backend/`)

- Núcleo em **Java 21 + Spring Boot 4 + Spring Modulith** (Modular Monolith), Postgres + pgvector, Flyway, RabbitMQ.
- RAG consultivo e read-only em Python + LlamaIndex (planejado para MVP2, via gRPC read-only).

## Convenção de camadas por módulo

Cada bounded context em `com.fitness.procoach.<modulo>` segue:

```text
<modulo>/
├── domain/          # Aggregate root, entidades, VOs, enums, portas (interfaces de repositório). SEM Spring/JPA.
├── application/     # Casos de uso / application services. Orquestra domínio + portas.
├── infrastructure/  # Adapters: JPA entities, repositórios Spring Data, mapeamento, eventos.
└── interfaces/      # Controllers REST (DTOs de entrada/saída), exception handlers do módulo.
```

Não acessar classes de `infrastructure`/`domain` de outro módulo diretamente — usar apenas classes públicas expostas pelo módulo (fachada em `application`) ou eventos de domínio pós-commit.

## Fluxo de execução no Backend

1. Confira o ticket vivo no GitHub Issues (fonte única de verdade para status e bloqueios; ver [`../docs/agents/issue-tracker.md`](../docs/agents/issue-tracker.md)) e leia os critérios de aceite correspondentes em [`USER_STORIES.md`](USER_STORIES.md) e [`SPEC.md`](SPEC.md).
2. Antes de alterar código, consulte o grafo do backend a partir da raiz do repo (`graphify explain`, `graphify callers`, `graphify tests`, `graphify path` sobre `graphify-out/graph.json`) para mapear dependências e impacto.
3. Implemente em camadas (`domain` → `application` → `infrastructure` → `interfaces`), mantendo o escopo estrito da task.
4. Escreva testes cobrindo os critérios de aceite, priorizando versionamento imutável, auditoria (`AuditLog`), soft-delete e isolamento multi-tenant/RBAC.
5. Rode `./mvnw test` e corrija qualquer falha, incluindo violações de fronteira no `ModulithArchitectureTest`.
6. Na raiz do repo, rode `graphify update .` para manter `graphify-out/` atualizado (AST local, sem custo de API).

## Comandos úteis

```bash
docker compose up -d                    # na raiz do repo: sobe Postgres+pgvector local
./mvnw test                             # testes + verificação de boundaries do Spring Modulith
./mvnw test -Dspring.profiles.active=h2 # testes de integração sem Docker (H2)
./mvnw spring-boot:run                  # sobe o núcleo (profile local automático)
graphify update .                       # na raiz do repo: atualiza graphify-out/
graphify explain "<Símbolo>"            # na raiz do repo: conexões de uma classe/método
graphify callers "<Símbolo>"            # na raiz do repo: quem chama o símbolo
graphify tests "<Símbolo>"              # na raiz do repo: testes relacionados ao símbolo
```
