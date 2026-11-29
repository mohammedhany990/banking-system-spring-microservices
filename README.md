# Hany Bank — Spring Microservices Banking System

A full-stack online banking platform: Spring Boot microservices behind a Spring Cloud Gateway, centralized configuration with Spring Cloud Config, service discovery with Eureka, RabbitMQ-backed notifications, and an Angular 18 frontend in English and Arabic.

## Features

**Accounts & money**
- Savings and current accounts with activation/deactivation
- Atomic, race-safe balance changes (single-statement debit/credit, proven by a 32-thread concurrency test)
- Deposits, withdrawals, and transfers with compensation on failure
- Idempotency-Key support on money operations (safe retries)
- Paged transaction history with date filters and CSV statement export

**Payments**
- Saved beneficiaries with server-side account validation
- Standing orders (weekly/monthly) with an hourly scheduler
- Bill payment with a biller catalog (electricity, water, internet, mobile)

**Cards**
- Issue Visa / Mastercard / Meeza debit, credit or payroll cards (Luhn-valid numbers)
- Freeze/unfreeze, per-card spending limit, permanent block
- Card numbers masked in API responses, CVV never stored

**Loans**
- Loan calculator (annuity math, exact to the piaster)
- Applications with admin approval/rejection
- Repayment schedule generated on approval

**Security**
- JWT auth: 15-minute access tokens, 30-day refresh tokens with rotation and reuse detection
- TOTP two-factor authentication (scan a QR code with any authenticator app)
- BCrypt password hashing, role-based access (CUSTOMER / ADMIN)
- Gateway validates every token and injects trusted identity headers
- Full audit trail of security events (logins, failures, 2FA and password changes)

**Frontend**
- Angular 18, fully responsive, English + Arabic with RTL
- Modern fintech design system (Inter type, CSS design tokens) with light and dark themes
- Dashboard, accounts, transfers, standing orders, cards, loans, bill pay, statements, notifications, settings, and an admin back office

## Architecture

```
                        ┌────────────┐
   Browser ──────────►  │  Frontend  │  Angular 18 + nginx (port 4200)
                        └─────┬──────┘
                              ▼
                        ┌────────────┐      ┌───────────────┐
                        │ API Gateway│ ───► │ Eureka Server │ (service discovery)
                        │  (port 8888)│     └───────────────┘
                        └─────┬──────┘      ┌───────────────┐
                              │ ◄────────── │ Config Server │ (centralized config, port 8889)
            ┌────────┬────────┼────────┬───┴────┬──────────┐
            ▼        ▼        ▼        ▼        ▼          ▼
         user    customer  bank-   transaction  card     loan
        service  service  account   service   service  service
         8087      8081    8082      8083      8085      8084
            │                                  │
            ▼                                  ▼
        PostgreSQL (one database per service)  RabbitMQ ──► notification service (8086)
                                                              └── retries + dead-letter queue + email (Mailhog locally)
```

- **Config server** serves `config-repo/` to every service. Precedence: environment variables > local `application.yml` > config server > packaged `defaults.yml`, so services also start standalone.
- **Gateway** strips client-supplied identity headers and injects `X-User-Id`, `X-Customer-Id`, `X-User-Role` from the validated JWT.

## Quick start (Docker)

Prerequisites: Docker with the compose plugin.

```bash
cp .env.example .env        # then edit .env: set JWT_SECRET and ADMIN_PASSWORD
docker compose up --build
```

Then open:
- **Banking app:** http://localhost:4200
- **API gateway:** http://localhost:8888
- **Eureka dashboard:** http://localhost:8761
- **Config server:** http://localhost:8889 (`/user-service/default` shows served config)
- **Mailhog (local email):** http://localhost:8025
- **RabbitMQ console:** http://localhost:15672

An admin user is seeded on first boot: username `admin`, password from `ADMIN_PASSWORD` in `.env`.

## Configuration

Every setting is an environment variable documented in `.env.example`. The compose file reads `.env` automatically. Highlights:

| Variable | Purpose | Default |
|---|---|---|
| `JWT_SECRET` | JWT signing secret (required in production) | none |
| `ADMIN_PASSWORD` | Seeded admin password | none |
| `BANKING_DEV_MODE` | Relaxes the JWT secret startup guard for local dev | `false` |
| `NOTIFICATION_EMAIL_ENABLED` | Send notification emails | `false` |
| `MAIL_HOST` / `MAIL_PORT` | SMTP server (Mailhog locally) | `mailhog:1025` |
| `ALLOWED_ORIGINS` | CORS origins on the gateway | `http://localhost:4200` |
| `DB_USERNAME` / `DB_PASSWORD` | PostgreSQL credentials | `banking` / `banking` |

Secrets live only in your local `.env` (gitignored). The repo never carries real credentials.

## Local development (without Docker)

You need Java 21, Maven (wrapper included), Node 20, PostgreSQL 16 and RabbitMQ.

```bash
createdb customer bankaccount "transaction" card loan notification userdb   # or run db/init.sql
./mvnw clean verify          # builds all services and runs the tests
# start each service: eureka-server, config-server, then the rest in any order
cd frontend && npm ci && npm start   # Angular dev server on http://localhost:4200
```

Each service also runs standalone: if the config server is unreachable it falls back to its packaged `defaults.yml`.

## Testing & CI

```bash
./mvnw clean verify          # unit + repository tests; concurrency IT runs when Docker is available
cd frontend && npx ng build  # frontend production build
```

GitHub Actions runs three jobs on every push:
1. **build** — full Maven build and test suite
2. **frontend** — `npm ci` + production build
3. **e2e-smoke** — builds every Docker image, starts the whole stack with compose, then registers a user and logs in through the gateway

## Project layout

```
api-gateway/      Spring Cloud Gateway (JWT validation, CORS, routing)
config-server/    Spring Cloud Config Server (serves config-repo/)
config-repo/      Centralized per-service configuration
eureka-server/    Service discovery
user/             Auth, users, 2FA, refresh tokens, audit trail
customer/         Customer profiles
bankaccount/      Accounts and atomic balance operations
transaction/      Transfers, history, statements, beneficiaries, standing orders, bill pay
card/             Card issuing and management
loan/             Loans, calculator, repayment schedules
notification/     RabbitMQ consumer, in-app + email notifications
frontend/         Angular 18 app (EN/AR)
db/init.sql       Database bootstrap
docs/             Work log and documentation
```

## Honest limitations

- Internal service-to-service calls trust the gateway-injected identity headers; individual services remain network-reachable inside the compose network. Front everything with the gateway in any real deployment.
- Standing orders run on an hourly schedule (not real-time).
- Billers are a static demo catalog; no real payment network is integrated.
- Email delivery requires a real SMTP account via the `MAIL_*` variables; locally, Mailhog captures everything.
