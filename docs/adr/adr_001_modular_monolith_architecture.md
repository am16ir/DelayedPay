# ADR-001: Capability-Based Modular Monolith Architecture

- **Status:** Accepted
- **Date:** 2026-12-18

## Context
PayLink / DelayedPay must implement wallet management, bill inquiries, payment processing, fraud checks, fee calculation, multi-biller integration, notifications, audit logging, and settlement reconciliation within a two-phase academic timeline while maintaining strict financial correctness and clear module boundaries.

## Options Considered
1. **Capability-Based Modular Monolith (Spring Boot, package-per-capability):**
   - **Pros:** Single deployable unit; local ACID database transactions for wallet holds, ledger entries, and payment transitions; faster development and testing; clear module boundaries through small ports (`BillerAdapter`, `FeeStrategy`, `PaymentCheck`, `PaymentRetryStore`).
   - **Cons:** Scales as a single process; requires team discipline to avoid cross-package coupling.
2. **Microservices:**
   - **Pros:** Independent deployment and per-service scaling.
   - **Cons:** Requires distributed transactions (Saga/compensation) for money movement, adds network latency and failure modes, and increases CI/CD and local Docker Compose complexity for a small team.

## Decision
Adopt a single Spring Boot 4.2.0 / Java 21 **modular monolith** organized into 12 capability packages (`accounts`, `auth`, `payment`, `fees`, `fraud`, `billercatalog`, `billerintegration`, `billinquiry`, `notifications`, `reconciliation`, `audit`, `shared`), each separated internally into controller/service/domain/repository slices.

## Consequences / Trade-offs
We gain strong transactional safety, simple local setup, and isolated biller changes (validated by the ElectroCo v2 change request staying confined to one adapter, its WireMock mappings, config, and test). We accept that scaling a single heavy module independently later would require extracting it into its own service.