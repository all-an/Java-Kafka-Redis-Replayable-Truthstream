# Project Plan: Order Flow with Kafka, Redis, Spring Boot & Angular

## 1. Goal

Demonstrate a durable, no-data-loss microservices flow where:

- **Kafka** is the source of truth (durable event log).
- **Redis** is a fast, disposable read cache, rebuildable from Kafka.
- **Spring Boot** microservices run locally (not in Docker) for fast iteration.
- **Kafka + Redis** run in Docker via `docker-compose`.
- **Angular** app visualizes the event flow in near real time (order created → payment processed → cache updated).

---

## 2. Architecture Overview

```
                 ┌─────────────────┐
   HTTP POST     │  order-service  │
 ───────────────►│  (Spring Boot)  │
                 └────────┬────────┘
                          │ 1. Save order (DB, transactional)
                          │ 2. Outbox row written in same TX
                          ▼
                 ┌─────────────────┐
                 │  outbox-poller  │  (scheduled task inside order-service)
                 └────────┬────────┘
                          │ 3. Publish OrderCreated event
                          ▼
                 ┌─────────────────┐
                 │  Kafka topic:   │
                 │  orders.created │
                 └────────┬────────┘
                          │
            ┌─────────────┴─────────────┐
            ▼                           ▼
  ┌─────────────────────┐       ┌─────────────────────────┐
  │  payment-service    │       │  order-view-service     │
  │  (Spring Boot)      │       │  (Spring Boot)          │
  │  consumes event,    │       │  consumes event,        │
  │  processes payment, │       │  writes materialized    │
  │  publishes          │       │  view into Redis        │
  │  PaymentProcessed   │       └─────────────┬───────────┘
  └─────────┬───────────┘                     │
            │ Kafka topic: payments.processed │
            ▼                                 │
  ┌───────────────────────┐                   │
  │  order-view-service   │◄──────────────────┘
  │  updates order status │
  │  in Redis             │
  └───────────┬───────────┘
              │ REST (read from Redis)
              ▼
  ┌───────────────────────┐
  │  Angular dashboard    │
  │  polls / WebSocket    │
  │  shows live flow      │
  └───────────────────────┘
```

**Key durability rule:** nothing is considered "done" until it's in Kafka. Redis only ever holds a *derived* view that can be wiped and rebuilt by replaying topics.

---

## 3. Microservices

| Service | Responsibility | Reads | Writes |
|---|---|---|---|
| `order-service` | Accepts order requests, persists to Postgres, writes outbox row in the same transaction | Postgres | Postgres (orders + outbox), Kafka (`orders.created`) |
| `payment-service` | Consumes `orders.created`, simulates payment processing | Kafka | Kafka (`payments.processed`) |
| `order-view-service` | Consumes both topics, maintains materialized order status in Redis, exposes REST for the dashboard | Kafka | Redis |
| `angular-dashboard` | Visualizes the flow: order created → payment processed → cache updated | REST (`order-view-service`) | — |

Each Spring Boot service is a separate Maven/Gradle project, run locally with `./mvnw spring-boot:run` (or your IDE), while Kafka, Zookeeper (or KRaft), Postgres, and Redis run in Docker.

---

## 4. Outbox Pattern (avoiding dual-write problem)

Instead of `order-service` writing to Postgres **and** publishing to Kafka as two separate operations (which can fail independently and cause data loss), it:

1. Writes the order row **and** an outbox row in a single DB transaction.
2. A scheduled poller (or Debezium/CDC in a more advanced version) reads unpublished outbox rows and publishes them to Kafka.
3. Marks the outbox row as published only after Kafka acknowledges (`acks=all`).

This guarantees: if the order was saved, the event *will* eventually reach Kafka — even if the service crashes right after the DB commit.

For this project, a simple `@Scheduled` poller is enough (no need for Debezium at this stage — can be a "phase 2" enhancement).

---

## 5. Kafka Configuration (durability-focused)

- `acks=all` on all producers.
- `min.insync.replicas` set appropriately (with a single-broker dev setup, this is mostly illustrative — will note it as a config that matters more in a multi-broker/prod setup).
- `enable.idempotence=true` on producers, to avoid duplicate events on retries.
- Consumers use manual offset commit **after** successful processing (commit-after-process, not auto-commit), so a crash mid-processing doesn't lose or skip events.
- Retention on topics: long enough (e.g. 7 days) to allow Redis to be rebuilt by replay if needed.

---

## 6. Redis Usage

- Redis stores only a **materialized view**: `order:{id} → { status, amount, updatedAt }`.
- TTL is optional (view can be kept indefinitely or expired since it's rebuildable).
- No critical writes ever land in Redis first — it's always downstream of Kafka.
- A "rebuild cache" admin endpoint on `order-view-service` can flush Redis and replay both topics from the beginning to demonstrate that Redis is disposable.

---

## 7. Docker Compose (infra only)

`docker-compose.yml` at the project root will define:

- `kafka` (KRaft mode, no Zookeeper needed — simpler for local dev)
- `postgres` (for `order-service`)
- `redis`
- Optional: `kafka-ui` or `redpanda-console` for inspecting topics visually while developing (nice-to-have for debugging, separate from the Angular dashboard).

Spring Boot services connect to these via `localhost:<port>` since they run outside Docker.

---

## 8. Angular Dashboard

Simple single-page app with:

- A form to create an order (POST to `order-service`).
- A live-updating list of orders, showing status transitions: `CREATED → PAYMENT_PENDING → PAID`.
- Polling `order-view-service`'s REST endpoint every ~1s (WebSocket/SSE can be a stretch goal, polling is enough to visualize the flow initially).
- Optional: a small "event log" panel showing raw events as they arrive, to make the Kafka flow visible/tangible.

---

## 9. Development Approach

**Clean code principles are mandatory** across every service and the Angular app — non-negotiable, reviewed on every change:

- **Meaningful names** — intention-revealing names for classes, methods, and variables; no cryptic abbreviations.
- **Small, single-purpose functions** — each does one thing at one level of abstraction; e.g. separate `saveOrder`, `writeOutboxEntry`, `publishEvent`, `markOutboxPublished` rather than one large method — each independently testable.
- **Few parameters** — prefer small request/response objects (DTOs/records) over long parameter lists; avoid boolean flag arguments.
- **Single Responsibility** — each class/module has one reason to change; separate web, domain, and infrastructure concerns.
- **DRY** — no copy-paste logic; extract shared behavior.
- **No dead code / no commented-out code** — delete it; git is the history.
- **Comments explain *why*, not *what*** — self-documenting code first; comments only for non-obvious rationale.
- **Fail fast & handle errors explicitly** — no swallowed exceptions; validate inputs at boundaries.
- **Consistent formatting** — enforced by a formatter/linter (e.g. Spotless for Java, ESLint/Prettier for Angular) in the build.
- **Boy Scout Rule** — leave code cleaner than you found it.

**Tests first** — for each unit of behavior (outbox row creation, event publishing, event consumption, Redis view update), a failing unit test is written before the implementation.

Test types per service:
  - Unit tests for business logic (mock Kafka/Redis/DB).
  - Integration tests using **Testcontainers** for Kafka, Postgres, and Redis, to verify the real flow end-to-end without relying on the shared dev Docker Compose stack.

---

## 10. Suggested Build Order (milestones)

1. **Infra bootstrap** — `docker-compose.yml` with Kafka, Postgres, Redis running and reachable.
2. **`order-service`** — REST endpoint, Postgres persistence, outbox table + poller, publish to `orders.created`. Unit + integration tests first.
3. **`payment-service`** — consumes `orders.created`, publishes `payments.processed`. Tests first.
4. **`order-view-service`** — consumes both topics, updates Redis, exposes GET endpoints for the dashboard. Tests first.
5. **`angular-dashboard`** — order creation form + live status list, wired to `order-view-service`.
6. **Resilience demo** — kill/restart a service or Redis mid-flow, show that Kafka retains events and Redis view self-heals via replay.
7. *(Stretch)* Replace manual outbox polling with Debezium CDC; add WebSocket/SSE push instead of polling in Angular.

---

## 11. Repository Layout (proposed)

```
project-root/
├── docker-compose.yml
├── project-plan.md
├── order-service/
├── payment-service/
├── order-view-service/
└── angular-dashboard/
```

Each Spring Boot service is a standalone Maven project with its own `pom.xml`, so they can be run/tested independently in an IDE.

---

## 12. Decisions

Guiding principle: **start simple, prove the pattern, defer complexity until it earns its place.** Every decision below has a clean upgrade path to the "more realistic" option later.

| Question | Decision | Rationale | Upgrade path |
|---|---|---|---|
| Kafka topology | **Single-broker (KRaft)** | The durability story lives in the app patterns (outbox, `acks=all`, idempotence, commit-after-process, replay-to-rebuild-Redis), not in broker replication. A 3-broker cluster costs Docker RAM and startup flakiness without teaching anything new here. | Spin up 3 brokers (config change, not a rewrite) when a replication demo is specifically wanted. |
| Angular updates | **Polling (~1s)** | Trivial to build and debug, and it makes the Kafka→Redis lag *visible* — you watch the status flip on the next poll, which is great for a demo. | Add **SSE** (one-directional server→client fits better than WebSocket) as the stretch goal. |
| Build tool | **Maven** | Already assumed by the plan (`./mvnw spring-boot:run`, per-service `pom.xml`). Best-documented path for Spring Boot + Testcontainers; multi-module Maven is well-trodden. | — |
| Outbox mechanism | **Manual `@Scheduled` poller** | It *is* the teaching exercise: `saveOrder`, `writeOutboxEntry`, `publishEvent`, `markOutboxPublished` are each written and unit-tested by hand. Debezium hides the mechanism. | Swap in Debezium CDC as phase 2 to show "same guarantee, less code." |

⚠️ **Single-broker caveat:** with RF=1, `acks=all` and `min.insync.replicas` are *illustrative only* (no replica to sync against). Note this in the Kafka config as "would matter with RF≥3."

With these locked, the next step is to scaffold the first service (`order-service`) with tests written first, following the outbox pattern described above.

---

## 13. Running & Debugging Locally (hard requirement)

The whole flow must be runnable and debuggable on a single developer machine — not just green tests in CI. Every design choice should keep the local run/observe/debug loop simple.

**What runs where**

- **In Docker (`docker-compose up -d`):** Kafka (KRaft), Postgres, Redis, and Kafka UI. Pure infra — no application code.
- **Natively on the machine (IDE / CLI, breakpoints attachable):** the three Spring Boot services and the Angular dashboard. These connect to the Docker infra via `localhost:<port>`.

**Startup sequence**
1. `docker-compose up -d` — brings up Kafka, Postgres, Redis, Kafka UI.
2. Start each Spring Boot service from the IDE or `./mvnw spring-boot:run` — order matters less thanks to Kafka buffering, but a sane order is `order-service` → `payment-service` → `order-view-service`.
3. `ng serve` for the Angular dashboard.

**Fixed ports (so nothing collides and URLs are predictable)**

| Component | Runs in | Port |
|---|---|---|
| `order-service` | Local | 8081 |
| `payment-service` | Local | 8082 |
| `order-view-service` | Local | 8083 |
| `angular-dashboard` (`ng serve`) | Local | 4200 |
| Kafka broker | Docker | 9092 |
| Postgres | Docker | 5432 |
| Redis | Docker | 6379 |
| Kafka UI | Docker | 8080 |

**Debuggability requirements**
- Each service runnable standalone from the IDE with breakpoints (plain Spring Boot main class — no fat launcher indirection).
- Every service exposes Spring Boot Actuator (`/actuator/health`, `/actuator/info`) so it's obvious what's up.
- Structured, correlated logging: an `orderId` (and ideally a trace/correlation id) is logged at each hop (order created → outbox published → payment processed → Redis view updated) so a single order can be followed across all three services in the console.
- **Visibility into each Docker store**, so state can be inspected mid-flow:
  - Kafka: **Kafka UI** (`localhost:8080`) to watch `orders.created` / `payments.processed`.
  - Postgres: inspect `orders` + `outbox` tables (e.g. see an outbox row flip from unpublished → published).
  - Redis: `redis-cli` / RedisInsight to watch `order:{id}` appear and change status.
- Config via `application.yml` + env-var overrides only (no hardcoded hosts), so the exact same jars run locally against the Docker infra.

**Manual end-to-end smoke path (the "see the flow" demo)**
1. `POST` an order to `order-service` (curl or the Angular form).
2. Watch the outbox row get published (Postgres + logs).
3. Watch `orders.created` land in Kafka (Kafka UI).
4. Watch `payment-service` consume it and emit `payments.processed`.
5. Watch `order-view-service` update `order:{id}` in Redis.
6. Watch the Angular dashboard flip `CREATED → PAYMENT_PENDING → PAID`.
7. **Resilience check:** flush Redis, hit the "rebuild cache" endpoint, confirm the view self-heals from Kafka replay.