# Hany Bank — Technical Documentation

**Version 1.0 — Spring Boot 3.5 / Spring Cloud 2025.0 / Java 21 / Angular 18**

## 1. Overview

Hany Bank is an online banking platform built as a set of Spring Boot microservices fronted by an API gateway, with centralized configuration, service discovery, asynchronous notifications and a bilingual (English/Arabic) Angular frontend. It supports the everyday workflows of a retail bank: accounts, deposits, withdrawals, transfers, standing orders, bill payment, cards, loans, notifications, and an administration back office.

Design goals, in priority order: correctness of money operations, security by default, honest verifiability (everything claimed is tested or explicitly listed as a limitation), and operability with a single command.

## 2. Architecture

### 2.1 Components

| Component | Port | Responsibility |
|---|---|---|
| frontend | 4200 | Angular 18 SPA served by nginx; proxies API calls to the gateway |
| api-gateway | 8888 | Spring Cloud Gateway: JWT validation on every request, CORS, header trust boundary, service routing via discovery locator |
| config-server | 8889 | Spring Cloud Config Server serving `config-repo/` (native profile) |
| eureka-server | 8761 | Service discovery |
| user | 8087 | Registration, login, refresh tokens, TOTP 2FA, roles, audit trail |
| customer | 8081 | Customer profile records |
| bankaccount | 8082 | Accounts and the only writer of balances |
| transaction | 8083 | Deposits/withdrawals/transfers, history, statements, beneficiaries, standing orders, bill pay |
| card | 8085 | Card issuing, freeze, limits, blocking |
| loan | 8084 | Applications, calculator, approval workflow, repayment schedules |
| notification | 8086 | RabbitMQ consumer, in-app notifications, email delivery |
| postgres | 5432 | One database per service (`db/init.sql`) |
| rabbitmq | 5672/15672 | Event bus for notifications |
| mailhog | 8025 | Local SMTP capture for development |

### 2.2 Request flow

1. The browser talks to nginx (frontend), which forwards `/<service-name>/...` calls to the gateway.
2. The gateway strips any client-supplied `X-User-Id`, `X-Customer-Id`, `X-User-Role` headers, validates the JWT, and injects those headers from the token claims.
3. Domain services authorize against the injected identity (ownership checks) and never trust the network.
4. Long-running or side-effecting work (notifications) is published to RabbitMQ and consumed with retries and a dead-letter queue.

### 2.3 Configuration management

Every service imports, in order: `optional:configserver` (from the config server) and `classpath:/defaults.yml` (packaged fallback). Effective precedence:

1. OS environment variables (what compose injects from `.env`)
2. Local `application.yml` (ports, application name, imports)
3. Config server (`config-repo/<service>.yml`, shared `application.yml`)
4. Packaged `defaults.yml`

A service starts with or without the config server; the config server is where operators tune shared behavior without rebuilding jars.

## 3. Security model

- **Passwords** are hashed with BCrypt.
- **Tokens**: 15-minute JWT access tokens signed with `JWT_SECRET` (the service refuses to boot with a weak/missing secret unless `BANKING_DEV_MODE=true`); 30-day refresh tokens with rotation — presenting an already-rotated refresh token revokes all of the user's sessions (reuse detection).
- **2FA**: TOTP (RFC 6238). Setup returns a secret and an `otpauth://` URL which the frontend renders as a QR code. Login with 2FA enabled answers `TOTP_REQUIRED` until the 6-digit code is supplied.
- **Roles**: `CUSTOMER` and `ADMIN`. Administrative endpoints (cross-account search, loan approval, full audit log) are enforced server-side.
- **Audit**: registration, login success/failure, TOTP changes and password changes are recorded with IP address.
- **Cards**: numbers are generated with a CSPRNG and pass the Luhn check; responses mask the number; CVV is never persisted.

## 4. Money correctness

- Balances change only through atomic single-statement `UPDATE ... SET balance = balance + ?` / `- ?` statements with a floor check (`balance >= amount` for debits). There is no "set absolute balance" endpoint.
- A 32-thread Testcontainers race test (`BankAccountConcurrencyIT`) proves concurrent debits never drive a balance negative; it runs on CI where Docker is available.
- Transfers debit the sender, credit the receiver, and compensate the sender if the credit fails, recording both legs.
- Money operations accept an `Idempotency-Key` header; duplicate submissions return the original result instead of double-charging (unique constraint backed).
- Insufficient funds returns HTTP 422; accessing another customer's resource returns 403.

## 5. API summary (via gateway on :8888)

All responses except loans and the CSV statement use the envelope `{ "success", "message", "data" }`.

| Area | Endpoint | Notes |
|---|---|---|
| Auth | `POST /user-service/api/v1/auth/register` | also provisions the customer profile |
| | `POST .../auth/login` | returns tokens, or `TOTP_REQUIRED` |
| | `POST .../auth/refresh`, `.../auth/logout` | rotation / revocation |
| | `GET .../auth/me` | current profile |
| | `POST .../auth/totp/setup`, `.../totp/enable`, `.../totp/disable` | 2FA lifecycle |
| | `POST .../auth/change-password` | |
| Accounts | `GET /bank-account-service/api/v1/bank-accounts/customer/{id}` | own accounts |
| | `POST /api/v1/bank-accounts` | open account |
| | `PATCH .../{id}/activate`, `.../{id}/deactivate` | |
| Transactions | `POST /transaction-service/api/v1/transactions/deposit|withdraw|transfer` | `Idempotency-Key` header |
| | `GET .../transactions/account/{id}?from&to&page&size` | paged history |
| | `GET .../transactions/account/{id}/statement` | CSV download |
| Payments | `GET|POST|DELETE /transaction-service/api/v1/beneficiaries[/{id}]` | |
| | `GET|POST|DELETE .../standing-orders[/{id}]` | hourly executor |
| | `GET .../billers`, `GET|POST .../bill-payments` | |
| Cards | `POST /card-service/api/v1/cards`, `GET .../cards/account/{id}` | |
| | `PUT .../cards/{id}/freeze|unfreeze|block|limit` | |
| Loans | `GET /loan-service/api/v1/loans/calculator?amount&termInMonths&interestRate` | annuity quote |
| | `POST .../loans/apply`, `GET .../loans/customer/{id}` | |
| | `GET .../loans/{id}/repayment-schedule` | |
| | `PUT .../loans/{id}/approve|reject` (admin) | |
| Notifications | `GET /notification-service/api/v1/notifications/customer/{id}` | |
| | `PUT .../notifications/{id}/read` | |
| Audit | `GET /user-service/api/v1/audit/me` | own events |
| | `GET /user-service/api/v1/audit?page&size` (admin) | full log |

## 6. Running the system

### 6.1 Docker (recommended)

```
cp .env.example .env     # set JWT_SECRET and ADMIN_PASSWORD
docker compose up --build
```

App: http://localhost:4200 — admin login: `admin` / `$ADMIN_PASSWORD`.

### 6.2 Local development

Java 21, Node 20, PostgreSQL 16 (create the databases from `db/init.sql`) and RabbitMQ are required. `./mvnw clean verify` builds and tests everything; start `eureka-server` and `config-server` first, then the other services in any order; `npm start` in `frontend/` serves the dev UI on port 4200 with the gateway expected on 8888.

### 6.3 Testing and CI

- `./mvnw clean verify` — unit tests (JWT, TOTP against the RFC 6238 vector, Luhn/card utils, loan calculator math), H2 repository tests, and the Docker-gated concurrency IT.
- Frontend: `npx ng build` (production configuration used by the Docker image).
- GitHub Actions: `build` (Maven), `frontend` (npm + ng build), `e2e-smoke` (builds all images, boots the full compose stack, registers and logs in a user through the gateway).

## 7. Known limitations

- Internal service calls trust gateway-injected identity headers; services are reachable inside the compose network. In production, restrict east-west traffic to the gateway.
- Standing orders execute on an hourly schedule, not in real time.
- Billers are a static demo catalog; no external payment network is integrated.
- Email requires real SMTP credentials (`MAIL_*`); locally, Mailhog captures mail.
- Notification history and some list endpoints are unpaged (sized for a demo portfolio).
