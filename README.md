# Replayable Truthstream — Kafka as Source of Truth, Redis as Disposable View

A learning project demonstrating a durable, no-data-loss microservices flow where **Kafka is the source of truth** and **Redis is a fast, disposable read cache** that can be wiped and rebuilt by replaying Kafka.

> **Order flow:** `order-service` → `orders.created` (Kafka) → `payment-service` → `payments.processed` (Kafka) → `order-view-service` → Redis → Angular dashboard.

- **What/why:** [`project-plan.md`](project-plan.md)
- **In-what-order (with checkable deliverables):** [`ROADMAP.md`](ROADMAP.md)
- **Interactive Architecture Animation:** [`docs/architecture-animation.html`](docs/architecture-animation.html) (design spec in [`ROADMAP-animation-doc.md`](ROADMAP-animation-doc.md))

**Standards:** clean code is mandatory (plan §9), tests are written first, and the whole flow must be runnable/debuggable locally (plan §13).

---

## What runs where

| Runs in **Docker** (infra) | Runs **natively** on your machine (app code) |
|---|---|
| Kafka (KRaft), Postgres, Redis, Kafka UI | 3 Spring Boot services + Angular dashboard |

The native services connect to the Docker infra over `localhost`.

## Prerequisites

- Docker + Docker Compose
- JDK 21 & Maven
- Node.js 18+ & npm (for `angular-dashboard`)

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

---

## 1. Bring up the Docker infrastructure (Phase 0)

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

Topics are created explicitly by the one-shot `kafka-init` container (auto-create is disabled) with 7-day retention, long enough to rebuild the Redis view by replay.

---

## 2. Run the Microservices & Dashboard (Phases 1–4)

Start each service in its own terminal from the repository root:

```bash
# Terminal 1 — order-service (:8081)
cd order-service
mvn spring-boot:run

# Terminal 2 — payment-service (:8082)
cd payment-service
mvn spring-boot:run

# Terminal 3 — order-view-service (:8083)
cd order-view-service
mvn spring-boot:run

# Terminal 4 — angular-dashboard (:4200)
cd angular-dashboard
npm install
npm start
```

Open `http://localhost:4200` to create orders, watch live transitions (`CREATED → PAYMENT_PENDING → PAID`), and trigger Redis cache rebuilds from Kafka.

---

## 3. Resilience Demo Runbook (Phase 5)

### Scenario A — Consumer Crash & Offset Catch-up (Zero Lost Events)
1. Stop `order-view-service` (`Ctrl+C` in Terminal 3).
2. Create 2–3 orders via the Angular dashboard (`http://localhost:4200`) or via `curl`:
   ```bash
   curl -X POST http://localhost:8081/orders \
     -H "Content-Type: application/json" \
     -d '{"customerId":"customer-resilience","amount":88.50}'
   ```
3. Observe in `order-service` and `payment-service` logs that `orders.created` and `payments.processed` events are published and correlated by `orderId=<uuid>`.
4. Restart `order-view-service` (`mvn spring-boot:run`). It resumes from its last manually committed Kafka offsets and materializes all missed orders into Redis with status `PAID`.

### Scenario B — Wipe Redis & Rebuild Materialized View by Replaying Kafka
1. Flush Redis completely:
   ```bash
   docker exec -it truthstream-redis redis-cli FLUSHALL
   ```
2. Verify the read model is empty:
   ```bash
   curl http://localhost:8083/orders
   # -> []
   ```
3. Trigger a full Kafka replay from offset `0` (either click **Flush Redis & Replay Kafka** in the Angular dashboard or call the admin endpoint):
   ```bash
   curl -X POST http://localhost:8083/admin/rebuild-cache
   ```
4. Query the read model again:
   ```bash
   curl http://localhost:8083/orders
   ```
   All historical orders are reconstructed in Redis with their final `PAID` state. Out-of-order replay between `orders.created` and `payments.processed` is handled idempotently by `OrderView.mergeOrderCreated`, so a `PAID` order is never downgraded back to `PAYMENT_PENDING`.

---

## 4. Running Tests & Code Formatting

```bash
# order-service (unit + WebMvc slice tests + Spotless check)
cd order-service && mvn test -Dtest=!OrderServiceIntegrationTest spotless:check

# payment-service (unit + EmbeddedKafka integration tests + Spotless check)
cd payment-service && mvn test verify

# order-view-service (unit + WebMvc + EmbeddedKafka replay integration tests + Spotless check)
cd order-view-service && mvn test verify
```

**Tear down:**

```bash
docker compose down       # stop containers, keep data (Kafka log + Postgres survive)
docker compose down -v    # wipe all data (fresh start)
```
