# ADR-003: Single PostgreSQL Database with Logical Ownership and Computed Ledger Balances

- **Status:** Accepted
- **Date:** 2026-12-18

## Context
Wallet holds, ledger entries, payment lifecycle transitions, idempotency keys, and audit logs must remain strictly consistent under concurrent requests (zero double charges and zero negative balances).

## Options Considered
1. **Single PostgreSQL 17 Database with Logical Table Ownership (25 tables, Flyway V1–V7):**
   - **Pros:** Strong ACID transactions across wallet holds, payments, and audit records; per-account concurrency serialization via `AccountLockGuard`; single versioned migration history via Flyway; simple local deployment.
   - **Cons:** Risk of cross-module reads if ownership boundaries are violated; single database instance acts as a single point of failure in local deployment; mixes Spring Data JPA and JDBC repository styles.
2. **Database-per-Module:**
   - **Pros:** Hard physical isolation and independent schemas per module.
   - **Cons:** Prevents cross-module ACID transactions, requires distributed consistency patterns, and increases backup/operational complexity.

## Decision
Use a single **PostgreSQL 17** database managed by Flyway (migrations V1–V7, 25 tables) with logical ownership assigned per capability package. Wallet balances are never overwritten directly; they are computed dynamically from ledger entries and active holds. Standard aggregates use Spring Data JPA repositories, while complex queries use explicit JDBC repositories (`JdbcBillerRepository`, `JdbcPaymentHistoryRepository`, `JdbcPaymentRetryStore`).

## Consequences / Trade-offs
We guarantee auditability and concurrency safety without distributed locking. We accept minor read overhead from computing balances from ledger entries, the need for discipline against cross-module reads, and the coexistence of JPA and JDBC persistence styles.