# Roadmap — Interactive Architecture Flow Animation (`architecture-animation.html`)

This document specifies the design, step-by-step payload journey, visual layout, and implementation roadmap for a standalone, interactive HTML/CSS/JS visualization page that animates a live payload traveling end-to-end through the **Replayable Truthstream** architecture.

---

## 1. Architecture Overview Being Visualized

```text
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

---

## 2. Goals of the Visual Animation Page

1. **Interactive Playback Controls**
   - **▶ Play / ⏸ Pause** button to run the full end-to-end flow automatically.
   - **⏮ Step Back / ⏭ Step Forward** buttons to inspect each architectural hop at your own pace.
   - **🔄 Reset** button and **Speed Selector** (`0.5x`, `1x`, `2x`).
   - **💥 Bonus Resilience Mode ("Wipe Redis & Replay Kafka")** button that animates `FLUSHALL` on Redis followed by offset rewind (`seekToBeginning`) from both Kafka topics to rebuild the Redis view.

2. **Animated Payload Packet & SVG Connector Paths**
   - Every arrow in the ASCII diagram is rendered as an SVG path (`<path>` with animated `stroke-dashoffset` and a glowing payload token `<circle>` / badge moving along the path coordinates).
   - At the fan-out point from `Kafka topic: orders.created`, the animation splits into **two concurrent payload packets**:
     - **Left branch:** travels to `payment-service (:8082)`.
     - **Right branch:** travels to `order-view-service (:8083)` to write `status = PAYMENT_PENDING` into Redis.

3. **Live Payload & State Inspector Sidebar**
   - As the payload enters each node, a side panel updates in real time to display:
     - **Current Step Title & Guarantee** (e.g., *Single ACID Transaction*, *Idempotent Producer `acks=all`*, *Manual Offset Commit `AckMode.MANUAL_IMMEDIATE`*).
     - **Exact JSON / SQL Payload** at that hop (highlighted syntax).
     - **Live Infrastructure State Mini-Cards** for **PostgreSQL** (`orders` + `outbox` table row), **Kafka** (`orders.created` and `payments.processed` partition offsets), and **Redis** (`order:{id}` JSON value).

---

## 3. Step-by-Step Animation Sequence (8 Stages)

| Step | Active Node(s) | Animated Path | Payload Shown in Inspector | Key Architectural Guarantee Highlighted |
|---|---|---|---|---|
| **Step 1: HTTP POST `/orders`** | Client → `order-service (:8081)` | Incoming HTTP arrow into `order-service` | `{"customerId": "customer-42", "amount": 49.99}` | REST request validated (`@Valid`); generates `orderId` (`UUID`). |
| **Step 2: Transactional Save (Order + Outbox)** | `order-service` → PostgreSQL | Internal DB write pulse | `orders` row (`status=CREATED`) + `outbox` row (`published=false`) | **Transactional Outbox Pattern**: both rows commit in the same ACID transaction—avoiding dual-write bugs. |
| **Step 3: Scheduled Outbox Poll & Publish** | `outbox-poller` → `Kafka topic: orders.created` | Vertical path from `outbox-poller` to `orders.created` | `OrderCreatedPayload`: `{"orderId":"...","customerId":"customer-42","amount":49.99,"status":"CREATED"}` | Producer sends with `acks=all` and `enable.idempotence=true`. Only marks `outbox.published = true` after broker ack. |
| **Step 4: Fan-Out Consumption from `orders.created`** | `orders.created` → `payment-service` **AND** `order-view-service` | **Dual split path** (left to `payment-service`, right to `order-view-service`) | Same `OrderCreated` event delivered to two independent consumer groups (`payment-service` and `order-view-service`). | Independent consumer groups allow parallel payment processing and read-model projection. |
| **Step 5: Initial Redis Materialized View (`PAYMENT_PENDING`)** | `order-view-service` → Redis | Right-branch write into `order:{id}` | Redis `SET order:{id}` → `{"id":"...","status":"PAYMENT_PENDING","amount":49.99}` + `SADD orders:index` | Offset committed manually (`acknowledgment.acknowledge()`) **only after** Redis write succeeds. |
| **Step 6: Payment Processed & Published** | `payment-service` → `Kafka topic: payments.processed` | Left-branch path down to `payments.processed` | `PaymentProcessedEvent`: `{"orderId":"...","paymentId":"...","status":"PAID","amount":49.99}` | `payment-service` commits its `orders.created` offset **only after** `payments.processed` is acknowledged by Kafka. |
| **Step 7: Redis View Updated to `PAID`** | `payments.processed` → `order-view-service` → Redis | Path from `payments.processed` into `order-view-service` + merge arrow from right branch | Redis `SET order:{id}` → `{"id":"...","status":"PAID","amount":49.99,"updatedAt":"..."}` | Idempotent state transition (`PAYMENT_PENDING → PAID`). Out-of-order replay safe (`mergeOrderCreated` never downgrades `PAID`). |
| **Step 8: Angular Dashboard Live Poll** | `order-view-service` → `Angular dashboard (:4200)` | Bottom path (`GET /orders` from Redis) | `200 OK` JSON array rendered as live status badge flipping `CREATED → PAYMENT_PENDING → PAID` | Fast `O(1)` reads served from disposable Redis cache without querying PostgreSQL or Kafka directly. |

---

## 4. Layout & Visual Architecture Specification

### 4.1 Screen Layout
- **Top Control Bar:**
  - Title + architecture badges (`Spring Boot 3`, `Apache Kafka KRaft`, `PostgreSQL Outbox`, `Redis Read Model`, `Angular`).
  - Playback buttons: `[ ▶ Play ]`, `[ ⏸ Pause ]`, `[ ⏮ Prev ]`, `[ ⏭ Next ]`, `[ 🔄 Reset ]`, `[ 💥 Simulate Redis Flush & Kafka Replay ]`.
  - Step progress bar (`Step 1 of 8` ... `Step 8 of 8`) with clickable step dots.
- **Left/Center Canvas (70% width):**
  - SVG + HTML node diagram matching the exact topology of the ASCII diagram in Section 1:
    1. `order-service (:8081)` (top center) with embedded `Postgres DB` badge.
    2. `outbox-poller (@Scheduled)` (below `order-service`).
    3. `Kafka topic: orders.created` (center hub, styled as a partitioned log).
    4. Left fork: `payment-service (:8082)` → `Kafka topic: payments.processed`.
    5. Right fork: `order-view-service (:8083)` (orders.created consumer) → merges with `order-view-service` (payments.processed consumer) + `Redis Cache (order:{id})`.
    6. Bottom node: `Angular dashboard (:4200)`.
- **Right Inspector Panel (30% width):**
  - **Active Step Card:** step number, title, and plain-English explanation of *why* this step prevents data loss.
  - **Live Payload Viewer:** dark-themed JSON/SQL code block showing the exact payload traveling along the active arrow.
  - **Storage State Snapshot:**
    - **Postgres `outbox` table:** `published: false` → `true`
    - **Kafka topics:** offset counters for `orders.created` and `payments.processed`
    - **Redis `order:{id}`:** `empty` → `PAYMENT_PENDING` → `PAID` (or `FLUSHED` → `REPLAYED -> PAID`)

---

## 5. Implementation Roadmap for the Animation Page ✅

Implemented in [`docs/architecture-animation.html`](docs/architecture-animation.html).

### Phase A — HTML Structure & Node Topology ✅
- [x] Create `docs/architecture-animation.html` (single self-contained HTML file).
- [x] Lay out the 7 diagram nodes using positioned SVG cards inside a responsive diagram stage (`920px × 790px` viewBox).
- [x] Add SVG overlay layer connecting each node with named `<path id="path-...">` elements and directional markers (`marker-end="url(#arrow)"`).

### Phase B — Visual Styling & States ✅
- [x] Apply dark theme matching `angular-dashboard` (`#070b14` canvas, `#131c31` cards, `#38bdf8` Created blue, `#f59e0b` Pending amber, `#10b981` Paid emerald, `#a855f7` Kafka purple).
- [x] Define CSS classes for node states:
  - `.arch-node` (subtle border)
  - `.arch-node.active` (glowing border + drop-shadow)
  - `.arch-node.completed` (emerald border)
  - `.arch-node.flushed` (rose alert flash during Redis wipe demo)

### Phase C — JavaScript Animation Engine & Controls ✅
- [x] Define the declarative `STEPS` array containing:
  - `id`, `title`, `description`, `guarantee`
  - `activeNodes`, `activePaths`
  - `payload`
  - `pgText`, `kafkaText`, `redisText`
- [x] Implement `animatePacketAlongPath(...)` using `SVGPathElement.getPointAtLength()` + `requestAnimationFrame` so the payload pill smoothly glides from source box to target box.
- [x] Support **simultaneous dual-packet animation** on Step 4 (`orders.created` fan-out to both `payment-service` and `order-view-service`).
- [x] Wire **Play / Pause / Next / Prev / Reset** controls and keyboard shortcuts (`Space` to play/pause, `←` / `→` to step).

### Phase D — "Wipe Redis & Replay Kafka" Animation Mode ✅
- [x] Add resilience replay mode triggered by the **💥 Wipe Redis & Replay Kafka** button (`Step 9`), animating the Redis flush flash and dual-topic replay from offset `0`.
