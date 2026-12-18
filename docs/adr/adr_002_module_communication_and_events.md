# ADR-002: Synchronous Core Calls with In-Process Domain Events

- **Status:** Accepted
- **Date:** 2026-12-18

## Context
Core payment steps (fraud checks, fee calculation, wallet hold, and external biller call) require immediate synchronous outcomes, whereas side effects (SMS/push notifications and reconciliation audit logging) should be decoupled from the core money transaction.

## Options Considered
1. **Synchronous Core Calls + In-Process Spring Events:**
   - **Pros:** Zero extra broker infrastructure; `@TransactionalEventListener(AFTER_COMMIT)` guarantees notifications are only created after the money transaction commits; DB-backed `NotificationWorker` retries failed deliveries (10, 30, and 60 seconds) and marks notifications `UNDELIVERED` after the 4th failed attempt.
   - **Cons:** Reconciliation events (`SettlementPaymentConfirmedEvent`, `SettlementPaymentFailedEvent`, `ReconciliationDiscrepancyDetectedEvent`) are handled synchronously via plain `@EventListener` during the admin request; the in-memory `TaskScheduler` for payment retries does not survive application restarts.
2. **External Message Broker (e.g., RabbitMQ / Kafka):**
   - **Pros:** Durable queues, replayability, dead-letter queues, and independent consumer scaling.
   - **Cons:** Additional operational and Docker Compose complexity, requiring a transactional outbox and broker failure-handling logic within the Phase 2 deadline.

## Decision
Use direct port calls for synchronous payment orchestration and **in-process Spring application events** for Notifications (`AFTER_COMMIT` + async executor + DB-backed retry worker) and Reconciliation (synchronous `@EventListener` handlers).

## Consequences / Trade-offs
We avoid broker ops overhead while cleanly decoupling notifications from core payment logic. We accept the durability limitation of in-memory payment retries and synchronous settlement listeners, and document a transactional outbox with a durable broker as the planned future evolution.