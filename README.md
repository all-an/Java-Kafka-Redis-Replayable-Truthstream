# Replayable Truthstream — Kafka as Source of Truth, Redis as Disposable View

A learning project demonstrating a durable, no-data-loss microservices flow where **Kafka is the source of truth** and **Redis is a fast, disposable read cache** that can be wiped and rebuilt by replaying Kafka.

> **Order flow:** `order-service` → `orders.created` (Kafka) → `payment-service` → `payments.processed` (Kafka) → `order-view-service` → Redis → Angular dashboard.

- **What/why:** [`project-plan.md`](project-plan.md)
- **In-what-order (with checkable deliverables):** [`ROADMAP.md`](ROADMAP.md)

**Standards:** clean code is mandatory (plan §9), tests are written first, and the whole flow must be runnable/debuggable locally (plan §13).

---

## What runs where

| Runs in **Docker** (infra) | Runs **natively** on your machine (app code) |
|---|---|
| Kafka (KRaft), Postgres, Redis, Kafka UI | 3 Spring Boot services + Angular dashboard |

The native services connect to the Docker infra over `localhost`.

## Prerequisites

- Docker + Docker Compose
- JDK 21 & Maven (for the services — added in later phases)
- Node + Angular CLI (for the dashboard — added in Phase 4)

## Ports

| Component | Runs in | Port |
|---|---|---|
| `order-service` | Local | 8081 |
| `payment-service` | Local | 8082 |
| `order-view-service` | Local | 8083 |
| `angular-dashboard` | Local | 4200 |
| Kafka broker | Docker | 9092 |
| Postgres | Docker | 5432 |
| Redis | Docker | 6379 |
| Kafka UI | Docker | 8080 |

## Phase 0 — Bring up the infra

```bash
docker compose up -d          # start Kafka, Postgres, Redis, Kafka UI
docker compose ps             # check health
docker compose logs -f kafka-init   # confirm topics were created
```

**Verify it's working:**

```bash
# Kafka topics (orders.created, payments.processed) — via Kafka UI or CLI:
open http://localhost:8080                       # Kafka UI

# Redis
docker exec -it truthstream-redis redis-cli ping # -> PONG

# Postgres
docker exec -it truthstream-postgres psql -U orders -d orders -c '\dt'
```

**Tear down:**

```bash
docker compose down       # stop containers, keep data (Kafka log + Postgres survive)
docker compose down -v    # wipe all data (fresh start; useful for the durability demo)
```

Topics are created explicitly by the one-shot `kafka-init` container (auto-create is disabled) with 7-day retention, long enough to rebuild the Redis view by replay.
