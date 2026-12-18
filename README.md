# PayLink (DelayedPay)

PayLink is a digital wallet and bill-payment backend built as a Spring Boot modular monolith using Java 21, Spring Boot 4.2.0, PostgreSQL 17, and Flyway.

- **Repository:** https://github.com/am16ir/DelayedPay
- **Demo Video (8 min):** https://youtu.be/j-7ZoKE0UEY

---

## Quick Start (2 Commands)

Prerequisites: **Docker** with **Docker Compose**. No manual `.env` file is required because all environment variables have safe local defaults in `compose.yaml`.

```bash
git clone [https://github.com/am16ir/DelayedPay.git](https://github.com/am16ir/DelayedPay.git) && cd DelayedPay
docker compose up --build -d
```

Once the containers are up:
- **API Base URL:** `http://localhost:8080`
- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`
- **Health Check:** `http://localhost:8080/actuator/health` (readiness: `http://localhost:8080/actuator/health/readiness`)

---

## Services & Ports

| Service | Container | Image / Build | Host Port | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| `app` | `delayedpay-app` | Local `Dockerfile` (Java 21) | `8080` | PayLink Spring Boot API |
| `db` | `delayedpay-db` | `postgres:17` | `5432` | PostgreSQL 17 database (`pg_isready` health check) |
| `electroco-mock` | `mock-electroco` | `wiremock/wiremock:3.9.1` | `8081` | ElectroCo mock biller |
| `aquaco-mock` | `mock-aquaco` | `wiremock/wiremock:3.9.1` | `8082` | AquaCo mock biller |
| `topupnet-mock` | `mock-topupnet` | `wiremock/wiremock:3.9.1` | `8083` | TopUpNet mock biller |

---

## Demo Credentials (Seeded Data)

Bootstrap accounts are seeded idempotently via Flyway:

| Role | Identifier | Password | Notes |
| :--- | :--- | :--- | :--- |
| `ADMIN` (`SUPER_ADMIN`) | `EMP-ADMIN-01` | `AdminPass#2026` | `user_id`: `11111111-1111-1111-1111-111111111101` |
| `AGENT` | `AGT-CAIRO-01` | `AgentPass#2026` | `user_id`: `11111111-1111-1111-1111-111111111102` |
| `CUSTOMER` | Register via API | Chosen at signup | Call `POST /api/v1/auth/register` (starts as `BASIC`) |
| `SUPPORT` | None | — | No `SUPPORT` user is seeded in the database migrations |

**Seeded POS Terminal (owned by `AGT-CAIRO-01`):**
- `account_id` (`posTerminalAccountId`): `33333333-3333-3333-3333-333333333301`
- `terminal_id`: `33333333-3333-3333-3333-333333333302`
- `serial_number`: `POS-CAIRO-001`
- `daily_bill_limit`: `50000.00` EGP

---

## Interactive CLI

A standalone Java 17+ CLI (using only standard JDK `HttpClient` and `Scanner`, outside `src/` so Spotless and JaCoCo are unaffected) is available to test the API interactively:

```bash
java cli/DelayedPayCli.java
```

---

## Configuration (Environment Variables)

All variables below are optional for local runs and default to the values in `compose.yaml` / `application.properties`:

| Variable | Default (`compose.yaml`) | Description |
| :--- | :--- | :--- |
| `APP_PORT` | `8080` | Exposed host port for `delayedpay-app` |
| `POSTGRES_DB` | `delayedpay` | PostgreSQL database name |
| `POSTGRES_USER` | `delayedpay` | PostgreSQL username |
| `POSTGRES_PASSWORD` | `delayedpay` | PostgreSQL password |
| `POSTGRES_PORT` | `5432` | Exposed host port for PostgreSQL |
| `ELECTROCO_PORT` | `8081` | Exposed host port for ElectroCo WireMock |
| `AQUACO_PORT` | `8082` | Exposed host port for AquaCo WireMock |
| `TOPUPNET_PORT` | `8083` | Exposed host port for TopUpNet WireMock |
| `ELECTROCO_BASE_URL` | `http://electroco-mock:8080` | ElectroCo base URL (`http://localhost:8081` outside Docker) |
| `ELECTROCO_SIGNING_SECRET` | `dev-electroco-v2-secret` | Signing secret for ElectroCo v2 |
| `AQUACO_BASE_URL` | `http://aquaco-mock:8080` | AquaCo base URL (`http://localhost:8082` outside Docker) |
| `TOPUPNET_BASE_URL` | `http://topupnet-mock:8080` | TopUpNet base URL (`http://localhost:8083` outside Docker) |
| `TOPUPNET_WEBHOOK_SECRET` | `dev-topupnet-webhook-secret` | Shared secret checked on `X-TopUpNet-Webhook-Secret` |
| `BILLER_TIMEOUT_MS` | `10000` | Outbound biller timeout in milliseconds |
| `NOTIFICATIONS_SMS_SIMULATE_FAILURE` | `false` | Force simulated SMS notification failures |
| `NOTIFICATIONS_PUSH_SIMULATE_FAILURE` | `false` | Force simulated push notification failures |

---

## API Overview (22 Endpoints)

Interactive schemas and Try-It-Out are available in Swagger UI at `http://localhost:8080/swagger-ui/index.html`.

| Group | Endpoints | Auth |
| :--- | :--- | :--- |
| **Authentication** | `POST /api/v1/auth/register`, `POST /api/v1/auth/login` | Public |
| **Wallet** | `GET /api/v1/wallets/me/balance`, `GET /api/v1/wallets/me/transactions` | `ROLE_CUSTOMER` |
| **Top Up** | `POST /api/v1/top-ups/card` (`ROLE_CUSTOMER`), `POST /api/v1/top-ups/agent-cash` (`ROLE_AGENT`) | Role-restricted JWT |
| **KYC** | `POST /api/v1/kyc` (`ROLE_CUSTOMER`), `POST /api/v1/admin/kyc/{id}/approve`, `POST /api/v1/admin/kyc/{id}/reject` | Role-restricted JWT |
| **Account Admin** | `POST /api/v1/admin/users/{id}/block`, `POST /api/v1/admin/users/{id}/unblock`, `POST /api/v1/admin/ledger-entries/{id}/reverse` | `ROLE_ADMIN` |
| **Biller Catalog** | `GET /api/billers`, `GET /api/billers/{code}`, `GET /api/billers/{code}/fields` | Any authenticated JWT |
| **Biller Admin** | `POST /api/admin/billers`, `PUT /api/admin/billers/{code}`, `POST /api/admin/billers/{code}/enable`, `POST /api/admin/billers/{code}/disable` | `ROLE_ADMIN` + `X-Actor-Id` header |
| **Bill Payments** | `POST /api/v1/payments` | `ROLE_CUSTOMER` or `ROLE_AGENT` |
| **TopUpNet Callback** | `POST /api/v1/callbacks/topupnet` | `X-TopUpNet-Webhook-Secret` header |
| **Support Search** | `GET /api/v1/support/payments/{paymentReference}` | `ROLE_SUPPORT` *(no seeded user)* |

---

## Testing & Code Quality

Requires **Java 21** and a running **PostgreSQL 17** instance (matches CI; WireMock containers are not required for `./mvnw verify`).

```bash
# 1. Start PostgreSQL only
docker compose up -d db

# 2. Check (or fix) Google Java Format via Spotless
./mvnw spotless:check
# ./mvnw spotless:apply

# 3. Run unit tests, PostgreSQL integration/concurrency tests, and JaCoCo coverage check (>= 70% line coverage on **/domain/**)
./mvnw --batch-mode clean verify
```

---

## Local Deployment, Health Check & Rollback

```bash
# Deploy a tagged image, check /actuator/health/readiness, and auto-rollback to .last_good_tag on failure
./scripts/deploy.sh <image-tag>

# Manual rollback to a previous good image tag
./scripts/rollback.sh <image-tag>

# Stop all containers
docker compose down

# Stop containers and wipe PostgreSQL data volume (resets Flyway migrations & seed data)
docker compose down -v
```

---

## Architecture Highlights

- **Modular Monolith:** Package-per-module Spring Boot architecture with `hibernate.ddl-auto=validate` and Flyway SQL migrations.
- **Dynamic Balance Calculation (FR-5):** No balance column is stored; `availableBalance` and `heldBalance` are computed from ledger entries and active holds using `BigDecimal` (scale 2, `HALF_UP`).
- **Append-Only Immutability:** `ledger_entries` and `audit_logs` are protected by PostgreSQL `BEFORE UPDATE OR DELETE` triggers and JPA `updatable = false` mappings; corrections use offsetting `REVERSAL` entries.
- **Atomic Audit Logging (FR-25):** `AuditService` enforces `Propagation.MANDATORY` so failed audit writes roll back the enclosing financial transaction.
- **Concurrency Safety:** `AccountLockGuard` acquires `PESSIMISTIC_WRITE` row locks on `financial_accounts` to serialize concurrent operations per wallet.
- **Security:** Stateless JWT authentication (`jjwt 0.12.6`) with role-based access control and constant-time webhook secret verification for TopUpNet callbacks.
- **Design Patterns & Event-Driven Flow:**
  - **Singleton / Transactional Guard:** `AccountLockGuard` and atomic audit logging.
  - **Strategy:** Fee and promo calculation.
  - **Chain of Responsibility:** Account, velocity, and limit checks.
  - **Observer / Event Consumer:** Event-driven notifications (3 SMS retries, then `Undelivered`) and reconciliation.
  - **State & Command:** Payment lifecycle transitions and scheduled retries (1, 5, and 15 minutes).
  - **Adapter & Factory:** Protocol isolation and adapter selection for `ElectroCo`, `AquaCo`, and `TopUpNet`.

---

## Team

| # | Member | Modules & Responsibilities | Design Patterns | Hard Cases | Additional Deliverables |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | Ramy Zaher | `accounts` & `wallet` (dynamic balance FR-5, KYC US-02, top-up US-04/US-05, account block US-21), `audit` (FR-25), `auth` & RBAC | Singleton / Transactional Guard (per-wallet lock & atomic audit) | #4: Two concurrent payments from one wallet (only one succeeds, no negative balance) | DB migrations (`V1__init_schema.sql`, seed data), ADR-03 (Data Ownership), Final Report |
| 2 | Amir Mostafa | Biller Catalog, Fees & Commissions, Fraud Checks, Notifications | Strategy (fees & promo), Chain of Responsibility (account/velocity/limit checks), Observer / Event Consumer (notifications) | #5: SMS outage on payment completion (payment completes, 3 retries then `Undelivered`) | Event-driven notifications / in-process event-driven notifications , ADR-01 & ADR-02, Quality Analysis page |
| 3 | Adham Amgad Eid | Payment Orchestrator (`payment`), Support Search (US-20) | State (valid lifecycle transitions), Command (retries at 1, 5, and 15 min) | #1: Duplicate idempotency key; #2: ElectroCo timeout > 10s (`Unknown`, no auto-refund) | CLI (`cli/DelayedPayCli.java`), OpenAPI docs (22 endpoints), 8-min demo video |
| 4 | Mohamed Atef | Biller Integration, Reconciliation (FR-26), ElectroCo v2 change request | Adapter & Factory (isolate ElectroCo, AquaCo, TopUpNet protocols) | #3: AquaCo reject (`Failed` -> `Refunded`); #6: Duplicate TopUpNet callback; #7: Nightly reconciliation mismatch; #8: Add new biller without core changes | 3 Mock Billers, Event-Driven Reconciliation, Docker Compose & GitHub Actions CI/CD, local deploy & rollback, load test (100 req/s), Deployment Comparison page |

---

## Demo video: https://youtu.be/j-7ZoKE0UEY

