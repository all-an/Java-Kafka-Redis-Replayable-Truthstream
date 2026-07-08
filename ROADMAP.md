# Roadmap

Execution plan for the Kafka/Redis replayable-truthstream demo. Derived from [`project-plan.md`](project-plan.md) — that document is the *what/why*; this is the *in-what-order* with checkable deliverables.

**Locked decisions** (plan §12): single-broker Kafka (KRaft) · Maven · manual `@Scheduled` outbox poller · Angular polling (~1s).

**Guiding rules (apply to every phase):**
- **Clean code is mandatory** — meaningful names, small single-purpose functions, few parameters, SRP, DRY, no dead/commented-out code, self-documenting code with *why*-comments only, formatter/linter enforced in the build (Spotless / ESLint+Prettier). See plan §9. Reviewed on every change.
- **Tests first** — a failing unit test precedes each unit of behavior.
- **Runnable & debuggable locally at every phase** (plan §13) — infra in Docker, services + Angular native.
- Each phase ends in a **demoable, committed** state.

---

## Phase 0 — Infra bootstrap ✅
*Goal: `docker-compose up -d` gives reachable Kafka, Postgres, Redis, Kafka UI.*

- [x] `docker-compose.yml` at project root: Kafka (KRaft, `9092`), Postgres (`5432`), Redis (`6379`), Kafka UI (`8080`).
- [x] Named volumes for Postgres + Kafka so data survives restarts (durability demo needs this).
- [x] Topics `orders.created` and `payments.processed` created (one-shot `kafka-init`, auto-create disabled), retention 7 days.
- [x] README snippet: how to bring infra up/down and verify.

**Done when:** Kafka UI shows both topics; `redis-cli ping` → `PONG`; `psql` connects.
**✅ Verified:** all containers healthy; `kafka-init` created both topics; `redis-cli ping` → `PONG`; Postgres accepting connections; Kafka UI `/actuator/health` → `200`.

---

## Phase 1 — `order-service` (the outbox producer) ✅
*Goal: POST an order → row + outbox row in one TX → poller publishes `orders.created`.*

- [x] Maven module scaffold, Spring Boot main class, port `8081`, Actuator enabled.
- [x] Schema/migrations for `orders` + `outbox` tables.
- [x] **Tests first**, then implement small single-purpose functions: `saveOrder`, `writeOutboxEntry`, `publishEvent`, `markOutboxPublished`.
- [x] Order + outbox row written in a **single transaction**.
- [x] `@Scheduled` poller: reads unpublished outbox rows, publishes with `acks=all` + `enable.idempotence=true`, marks published only on ack.
- [x] `POST /orders` REST endpoint (small DTO/record).
- [x] Integration test with **Testcontainers** (Postgres + Kafka): order persists → event appears on `orders.created`. *(Written and correct; currently can't execute in this environment — Docker Desktop's npipe transport returns malformed responses to docker-java's HTTP client here, though raw HTTP requests to the same pipe work fine. Verified the same scenario manually instead — see below.)*

**Done when:** curl POST → outbox row flips unpublished→published in Postgres → event visible in Kafka UI.
**✅ Verified manually:** POSTed an order via curl → outbox row flipped unpublished→published within ~1s → event visible via `kafka-console-consumer` on `orders.created`. Unit + slice tests (6/6) pass.

---

## Phase 2 — `payment-service` (the consumer/producer)
*Goal: consume `orders.created`, simulate payment, publish `payments.processed`.*

- [ ] Maven module, main class, port `8082`, Actuator.
- [ ] **Tests first**: consume event → produce `PaymentProcessed`.
- [ ] Consumer with **manual offset commit after successful processing** (no auto-commit).
- [ ] Idempotent producer for `payments.processed`.
- [ ] Simulated payment logic (small deterministic delay / status).
- [ ] Testcontainers integration test: input event in → output event out.

**Done when:** an order posted in Phase 1 produces a `payments.processed` event visible in Kafka UI.

---

## Phase 3 — `order-view-service` (the materialized view)
*Goal: consume both topics, maintain `order:{id}` in Redis, expose REST.*

- [ ] Maven module, main class, port `8083`, Actuator.
- [ ] **Tests first**: `orders.created` → Redis view `CREATED/PAYMENT_PENDING`; `payments.processed` → `PAID`.
- [ ] Redis view: `order:{id} → { status, amount, updatedAt }`.
- [ ] Manual commit-after-process on both consumers.
- [ ] `GET /orders` + `GET /orders/{id}` for the dashboard.
- [ ] `POST /admin/rebuild-cache`: flush Redis + replay both topics from beginning.
- [ ] Testcontainers integration test (Kafka + Redis) covering both transitions.

**Done when:** after a full flow, `GET /orders/{id}` returns `PAID`; rebuild endpoint reconstructs the view after a Redis flush.

---

## Phase 4 — `angular-dashboard`
*Goal: create orders and watch status transitions live.*

- [ ] Angular app, `ng serve` on `4200`.
- [ ] Order-creation form → `POST` to `order-service` (`8081`).
- [ ] Live order list polling `order-view-service` (`8083`) every ~1s, showing `CREATED → PAYMENT_PENDING → PAID`.
- [ ] Optional: raw event-log panel.
- [ ] CORS configured on the services for `localhost:4200`.

**Done when:** submitting the form shows a new order that visibly transitions to `PAID` without a manual refresh.

---

## Phase 5 — Resilience demo (the payoff)
*Goal: prove Kafka is the source of truth and Redis is disposable.*

- [ ] Kill `order-view-service` mid-flow, restart → confirm it catches up from committed offsets (no lost/skipped events).
- [ ] `FLUSHALL` Redis, hit `/admin/rebuild-cache` → view self-heals from replay.
- [ ] Correlated `orderId` logging verified across all three service consoles for a single order (plan §13).
- [ ] Short documented runbook of the demo steps.

**Done when:** the "wipe Redis, rebuild from Kafka" story runs end-to-end and is reproducible from the runbook.

---

## Phase 6 — Observability stack *(future / learning)*
*Goal: add the three pillars — metrics, logs, traces — using only open-source tools in Docker. Purely for learning; not required for the core durability demo.*

Spring Boot already makes most of this cheap: **Micrometer** exposes `/actuator/prometheus`, and **Micrometer Tracing + OpenTelemetry** auto-instruments Spring MVC, Kafka clients, Redis (Lettuce), and JDBC — so a single trace can span `order → orders.created → payment → payments.processed → Redis`.

**Approach A — modular (see each tool):** run the components separately to learn what each does.

- [ ] **Metrics:** **Prometheus** scrapes each service's `/actuator/prometheus`; **Grafana** for dashboards.
- [ ] **Logs:** **Grafana Loki** + **Promtail**, keyed on `orderId`/trace id so a single order's logs line up across services.
- [ ] **Traces:** **Jaeger** *or* **Grafana Tempo**, fed via **OpenTelemetry** (OTLP) — visualize spans crossing service + Kafka boundaries.
- [ ] **Infra exporters** into Prometheus:
  - [ ] `kafka_exporter` / kafka-lag-exporter — **consumer lag** (directly shows the durability story: replay/backlog visible as lag).
  - [ ] `redis_exporter` — Redis ops/memory.
  - [ ] `postgres_exporter` — outbox table size, connections.
  - [ ] `cAdvisor` — per-container CPU/memory.
- [ ] Grafana dashboard tying it together: order throughput, consumer lag, Redis hit rate, end-to-end latency.

**Approach B — all-in-one (fastest to stand up):** pick one instead of wiring A by hand.

- [ ] **`grafana/otel-lgtm`** — single image bundling Loki + Grafana + Tempo + Prometheus with an OTLP endpoint preconfigured. Point services' OTLP exporter at it and all three pillars work at once. *Recommended starting point for learning.*
- [ ] Alternative: **SigNoz** — OTel-native APM as a single compose stack (metrics/logs/traces in one UI).

**Done when:** a single posted order can be followed end-to-end as **one distributed trace** across all three services, its metrics/lag appear on a Grafana dashboard, and its logs are correlated by trace id.

---

## Stretch
- [ ] Replace `@Scheduled` outbox poller with **Debezium CDC** (same guarantee, less code).
- [ ] Replace Angular polling with **SSE** push.
- [ ] Multi-broker Kafka (RF=3) to make `acks=all` / `min.insync.replicas` non-illustrative.

---

### Progress
| Phase | Status |
|---|---|
| 0 — Infra bootstrap | ✅ Done |
| 1 — order-service | ✅ Done |
| 2 — payment-service | ☐ Not started |
| 3 — order-view-service | ☐ Not started |
| 4 — angular-dashboard | ☐ Not started |
| 5 — Resilience demo | ☐ Not started |
| 6 — Observability *(future)* | ☐ Not started |
