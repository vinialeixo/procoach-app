# Pro Coach

> An evidence-based, **coach-led** platform for bodybuilding professionals — built for high traceability, auditability, and scientific rigor.

[![Status](https://img.shields.io/badge/status-in%20development-blue)]()
[![Backend](https://img.shields.io/badge/backend-Java%2017%20%2B%20Spring%20Boot%203.x-green)]()
[![RAG](https://img.shields.io/badge/RAG-Python%20%2B%20LlamaIndex-yellow)]()
[![DB](https://img.shields.io/badge/db-PostgreSQL%20%2B%20pgvector-blue)]()

---

## Overview

**procoach** is a B2B SaaS platform that helps bodybuilding coaches manage athletes,
physical assessments, versioned diets and training programs, and a scientific knowledge base.

The product is built on a single, non-negotiable philosophy:

- **The platform does not replace the coach.**
- **The final decision always belongs to the coach.**
- **Changes are never overwritten** — every modification is versioned and auditable.

An optional AI assistant (RAG) suggests, justifies, and cites evidence — but it is strictly
**read-only** and never makes decisions on its own.

---

## Core Principles

- **Domain-Driven Design (DDD)** — rich domain model organized by bounded contexts.
- **Clean Architecture** — the domain layer is framework-agnostic.
- **SOLID & Clean Code** — maintainable, testable, decoupled components.
- **Event-Driven Architecture** — domain events + asynchronous integration.
- **Coach-led AI** — assistive, evidence-based, and read-only.
- **Full auditability** — immutable audit log and chained versioning.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Transactional core | Java 17 + Spring Boot 3.x |
| Modular monolith | Spring Modulith |
| Persistence | JPA/Hibernate + Flyway |
| Event Sourcing / CQRS | Axon Framework (or a manual PostgreSQL event store) |
| Security | Spring Security (RBAC + MFA) |
| Messaging | RabbitMQ / Kafka |
| Database | PostgreSQL + pgvector |
| Object storage | S3-compatible (MinIO / AWS S3) |
| RAG service | Python + LlamaIndex + LlamaParse |
| Core <-> RAG communication | gRPC (read-only) |
| Frontend (MVP) | Web SPA |

---

## Architecture

The system is a **modular monolith** (Spring Modulith) with clearly bounded contexts. A separate,
**stateless and read-only** Python RAG service handles AI-assisted suggestions over a corpus of
scientific PDFs.

```
                 Web SPA
                    |
                    v  HTTPS / REST
   +--------------------------------------------+
   |  Transactional Core (Java / Spring Boot)   |
   |  Athletes | Assessment | Nutrition |       |
   |  Training | Library | Check-ins |          |
   |  Security/RBAC | Audit / Event Store        |
   +------+-----------------------+-------------+
          | JPA/Hibernate         | gRPC (read-only)
          v                       v
   PostgreSQL + pgvector   RAG Service (Python)
          ^                  LlamaIndex + LlamaParse
          | Object Storage (S3)      | events
   PDFs / Photos            Message Broker (RabbitMQ/Kafka)
```

### Key Architecture Decisions (ADRs)
- **ADR-001** — Modular monolith in Java/Spring Boot with Spring Modulith.
- **ADR-002** — Selective Event Sourcing for critical aggregates (Diet, Training, Protocol).
- **ADR-003** — Isolated, read-only, stateless Python RAG service (the AI never writes to the domain).
- **ADR-004** — LlamaIndex + LlamaParse for high-quality PDF parsing and cited answers.
- **ADR-005** — Web-first delivery; mobile app in a later phase.

---

## Bounded Contexts (Epics)

| Epic | Context |
|---|---|
| E1 | Athlete management (multiple protocols, status, soft-delete) |
| E2 | Physical assessment (auto calculations: BMI, BMR, TDEE, evolution) |
| E3 | Nutrition (versioned diets + approval workflow) |
| E4 | Training (periodization, sets/reps/load/intensity) |
| E5 | Check-ins (athlete submissions + AI comparative analysis) |
| E6 | AI assistant (RAG, with citations and read-only guardrail) |
| E7 | Knowledge base (versioned scientific concepts) |
| E8 | Exercise library |
| E9 | Security (RBAC: Coach vs. Athlete + MFA) |
| E10 | Auditing & versioning (cross-cutting) |

---

## Roadmap

### MVP (v1.0) — Coach-led core (Web)
Foundation (Spring Modulith, event store, RBAC + MFA, audit log, infra) + E1, E2, E3, E4, E8, E9, E10.
**No AI/RAG and no mobile yet.**

### MVP2 (v1.1) — Intelligence & engagement
E7 Knowledge Base, E6 RAG/AI assistant (cited suggestions + read-only guardrail), E5 Check-ins.

### Post-MVP2
Mobile app (API reuse), advanced analytics/reports, expansion to other sports/niches.

---

## Getting Started

> Prerequisites: JDK 21, Maven (via `mvnw`), Docker. Python 3.11+ only for the RAG service (MVP2).

### Rodando o backend localmente (Windows / PowerShell)

O banco da aplicação é **Postgres em todos os ambientes**; H2 existe apenas para teste
de integração (perfil `h2`, ver seção Testing). O fluxo local não exige flags:

```powershell
# 1. Na raiz do repo: Postgres 16 + pgvector
docker compose up -d

# 2. Em backend/: sobe a API
./mvnw spring-boot:run
```

Como funciona:

- `application.properties` aponta por default para `jdbc:postgresql://localhost:5432/procoach`
  (sobrescreva com `DB_URL`/`DB_USER`/`DB_PASSWORD`).
- O `spring-boot-maven-plugin` ativa o profile `local` automaticamente; ele contém
  **somente** o segredo JWT de desenvolvimento.
- O Flyway roda as migrations no startup; não é preciso `./mvnw flyway:migrate`.
- Swagger: http://localhost:8080/swagger-ui.html | API docs: `/v3/api-docs`
- Health: http://localhost:8080/actuator/health/readiness

Tudo em containers (API + Postgres + Mailpit):

```powershell
docker compose --profile app up -d --build
```

Stack completa com a SPA em Nginx (`http://localhost:5173`):

```powershell
docker compose --profile pilot up -d --build
```

### Rodando no IntelliJ IDEA

1. Suba o Postgres: `docker compose up -d` na raiz do repo.
2. `Run` > `Edit Configurations...` > `+` > **Spring Boot**:
   - **Main class:** `com.fitness.procoach.ProcoachApplication`
   - **Active profiles:** `local`
   - **JRE:** 21, **Working directory:** `backend/`
3. Run.

> Importante: em ambiente dev (jar/container) o profile `local` **não** é ativado.
> Lá `PROCOACH_JWT_SECRET` é obrigatório; sem ele a aplicação falha no startup.

```bash
# 1. Clone the repository
git clone https://github.com/<org>/procoach.git
cd procoach

# 2. Start infrastructure (PostgreSQL + pgvector)
docker compose up -d

# 3. Start the transactional core (na pasta backend/)
./mvnw spring-boot:run

# 4. (MVP2) Start the RAG service
cd rag-service
pip install -r requirements.txt
python -m app.main
```

Environment variables (example, ambiente dev):

```env
DB_URL=jdbc:postgresql://<host>:5432/procoach
DB_USER=procoach
DB_PASSWORD=changeme
PROCOACH_JWT_SECRET=<segredo-forte-com-32-bytes-ou-mais>
PORT=8080
```

---

## Testing

```bash
# Unit + integration tests (core)
./mvnw test

# RAG service tests
cd rag-service && pytest

# Sem Docker: H2 em memória para os testes de integração (o H2 é exclusivo de teste;
# a aplicação local sempre usa Postgres). O schema vem das entidades JPA e as
# migrações Flyway não são exercitadas. Use o comando acima (Testcontainers) para validá-las.
./mvnw test -Dspring.profiles.active=h2
```

> `./mvnw test` sobe um Postgres descartável via Testcontainers e **exige o Docker rodando**
> (`docker info` deve responder). Sem Docker, use o perfil `h2` (comando acima).
> Se o teste falhar com "Could not find a valid Docker environment", é só iniciar o Docker Desktop.

Testing focuses heavily on **auditability and non-overwriting versioning**, RBAC authorization,
diet approval workflow, and the AI read-only guardrail.

---

## Contributing

1. Create a feature branch from `main`.
2. Follow DDD, Clean Architecture, and Clean Code conventions.
3. Every domain change must preserve versioning and produce audit entries.
4. Open a Pull Request with a clear description and passing tests.

---

## License

Proprietary — All rights reserved to procoach.
