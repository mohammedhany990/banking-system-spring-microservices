# Hany Bank: Spring Microservices Banking System

![Java 21](https://img.shields.io/badge/Java-21-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-microservices-6db33f) ![Angular 18](https://img.shields.io/badge/Angular-18-dd0031) ![Docker Compose](https://img.shields.io/badge/Docker-Compose-2496ed) ![CI](https://github.com/mohammedhany990/banking-system-spring-microservices/actions/workflows/ci.yml/badge.svg)

A full-stack online banking platform: Spring Boot microservices behind a Spring Cloud Gateway, centralized configuration with Spring Cloud Config, service discovery with Eureka, RabbitMQ-backed notifications, and an Angular 18 frontend in English and Arabic (with RTL), in light and dark themes.

<p align="center">
  <img src="docs/screenshots/dashboard-dark.png" alt="Hany Bank dashboard in the dark theme" width="860">
</p>

## Screenshots

Every image below was captured by the Playwright journey that runs in CI against the real docker compose stack (Chromium, 1280x800 desktop and 375px phone), so they show the app as it actually runs. The data is a throwaway test user.

| Accounts | Transfers |
|---|---|
| ![Accounts](docs/screenshots/accounts.png) | ![Transfers](docs/screenshots/transfers.png) |
| **Cards (freeze, limit, block)** | **Cards, dark theme** |
| ![Cards](docs/screenshots/cards.png) | ![Cards in dark theme](docs/screenshots/cards-dark.png) |
| **Loans and repayment schedule (dark)** | **Statements and CSV export** |
| ![Loans](docs/screenshots/loans-dark.png) | ![Statements](docs/screenshots/statements.png) |
| **Standing orders** | **Bill pay** |
| ![Standing orders](docs/screenshots/standing-orders.png) | ![Bill pay](docs/screenshots/bill-pay.png) |
| **Two-factor authentication (TOTP)** | **Admin back office** |
| ![Two-factor setup](docs/screenshots/two-factor.png) | ![Admin](docs/screenshots/admin.png) |

**Arabic with right-to-left layout**

![Arabic RTL](docs/screenshots/arabic-rtl.png)

**Phone**

<p>
  <img src="docs/screenshots/mobile-dashboard.png" alt="Mobile dashboard" width="260">
  &nbsp;
  <img src="docs/screenshots/mobile-drawer.png" alt="Mobile navigation drawer" width="260">
</p>

## Features

**Accounts & money**
- Savings and current accounts with activation/deactivation
- Atomic, race-safe balance changes (single-statement debit/credit, proven by a 32-thread concurrency test)
- Deposits, withdrawals, and transfers with compensation on failure
- Idempotency-Key support on money operations (safe retries)
- Paged transaction history with date filters and CSV statement export
- Customer-set daily and monthly transfer ceilings, enforced in the transaction service before the sender is debited

**Payments**
- Saved beneficiaries with server-side account validation
- Standing orders (weekly/monthly) with an hourly scheduler
- Bill payment with a biller catalog (electricity, water, internet, mobile)

**Cards**
- Issue Visa / Mastercard / Meeza debit, credit or payroll cards (Luhn-valid numbers, reserved demo prefix)
- One authorisation point for every card payment: status, expiry, international use, then the per-payment and per-day/week/month limits, all decided on the server
- International use is a stored switch, off by default: a foreign-currency payment is refused in code, not hidden on a screen
- Freeze, unfreeze, replace, report lost and cancel, each writing an audit entry
- PIN stored as a salted PBKDF2 hash, never returned by any endpoint, changed only with the current PIN and locked after three wrong tries
- Activity list of every payment attempt, declines included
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
cp .env.example .env        # then edit .env: set JWT_SECRET (the admin login has a default)
docker compose up --build
```

Then open:
- **Banking app:** http://localhost:4200
- **API gateway:** http://localhost:8888
- **Eureka dashboard:** http://localhost:8761
- **Config server:** http://localhost:8889 (`/user-service/default` shows served config)
- **Mailhog (local email):** http://localhost:8025
- **RabbitMQ console:** http://localhost:15672

### Accounts you can sign in with

| Who | Sign in with | Password |
|---|---|---|
| Administrator (the back office at `/admin`) | `admin@admin.com` | `12345678` |
| Customer | create one on `/register` | what you choose |

A customer signs in with their email address and password; the sign-in screen asks for nothing else.
There is no username to remember, and no separate username field on the registration form.

The administrator is seeded by the user service and **repaired on every boot**: if an administrator
already exists, that account is moved to the login above rather than a second administrator
appearing beside it. Change `ADMIN_USERNAME`, `ADMIN_EMAIL` and `ADMIN_PASSWORD` in `.env` to seed a
different one; the values above are the defaults, and they are what the browser test signs in with.

Email is delivered by default, into MailHog rather than out of the machine: the transfer confirmation code, the password reset code and every notice a customer gets land at http://localhost:8025 while you run locally. Nothing leaves your computer. A real deployment sets `NOTIFICATION_EMAIL_ENABLED=false` and the `MAIL_*` variables for its own SMTP account.

## Configuration

Every setting is an environment variable documented in `.env.example`. The compose file reads `.env` automatically. Highlights:

| Variable | Purpose | Default |
|---|---|---|
| `JWT_SECRET` | JWT signing secret (required in production) | none |
| `ADMIN_USERNAME` / `ADMIN_EMAIL` | Seeded administrator login | `admin@admin.com` |
| `ADMIN_PASSWORD` | Seeded administrator password | `12345678` |
| `INTERNAL_SERVICE_TOKEN` | What one service presents when it calls another on the bank's own business, with no customer behind it (registration, a scheduled standing order). The gateway strips it from anything arriving from outside. A service refuses to start without it. | `banking-internal-dev-token` in docker compose |
| `BANKING_DEV_MODE` | Relaxes the JWT secret startup guard for local dev | `false` |
| `NOTIFICATION_EMAIL_ENABLED` | Send notification emails, into MailHog locally | `true` |
| `MAIL_HOST` / `MAIL_PORT` | SMTP server (Mailhog locally) | `mailhog:1025` |
| `ALLOWED_ORIGINS` | CORS origins on the gateway | `http://localhost:4200` |
| `DB_USERNAME` / `DB_PASSWORD` | PostgreSQL credentials | `banking` / `banking` |

Secrets live only in your local `.env` (gitignored). The repo never carries real credentials.

## Metrics and tracing

Every service answers `/actuator/prometheus`. Read one service directly, or through the gateway:

```bash
curl -s http://localhost:8888/account-service/actuator/prometheus | grep '^http_server_requests'
```

What is there: request rate and latency per endpoint, error rate (by status, and by our own
`bank_api_failures_total` counter keyed by the failure code), HikariCP connection pool
saturation, and the JVM basics. Logback event counters, HTTP sessions, JVM class counts and
process file descriptors are switched off: they are noise for this project.

Every log line carries the service name, trace id and span id, and the browser starts the
trace, so a failing call in the UI shows the trace id of that call under the error message.
One id, then:

```bash
docker compose logs | grep <trace-id>
```

### Statements and PDF

The statement page prints through the browser: Print / Save as PDF opens the browser's dialog
and the file comes from its own engine. That is deliberate, not a shortcut. A server-side PDF
library renders Arabic letters unjoined and in the wrong order, and I checked that by building
one and looking at the page: the Arabic was missing and only the numbers came through. The
browser shapes both languages correctly.

If a one-click server-generated PDF is wanted later, the honest route is a headless browser in
the stack, because the shaping is the part that fails, not the PDF writing.

### Seeing the waterfall (optional)

The Zipkin container is behind a compose profile and does not start by default. It is one
container with no storage backend to run, and on a laptop that already carries Postgres,
Redis, RabbitMQ and seven services it should not be memory nobody asked for.

```bash
TRACING_EXPORT=true docker compose --profile tracing up -d
# then open http://localhost:9411
```

Stop exporting with `docker compose stop zipkin` and unset `TRACING_EXPORT`, or just start
the stack without the profile. With export off, the services still trace and still write
trace ids to their logs; only the export to Zipkin is off.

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
1. **build**: full Maven build and test suite
2. **frontend**: `npm ci` + production build
3. **e2e-smoke**: builds every Docker image, starts the whole stack with compose, registers a user and logs in through the gateway, then runs the Playwright journey in real Chromium. The journey covers accounts, deposits, transfers, statements, cards, loans (including admin approval and the repayment schedule), bill pay, standing orders, 2FA, dark theme, Arabic RTL, phone viewports and the mobile drawer. It also checks that the sidebar spans the full viewport height at several scroll positions in light, dark and RTL. Screenshots are uploaded as the `journey-screenshots` artifact.

## Project layout

```
api-gateway/      Spring Cloud Gateway (JWT validation, CORS, routing)
config-server/    Spring Cloud Config Server (serves config-repo/)
config-repo/      Centralized per-service configuration
eureka-server/    Service discovery
user/             Auth, users, 2FA, refresh tokens, audit trail
customer/         Customer profiles
account/          Accounts and atomic balance operations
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
- Transfer limits are the customer's own daily and monthly ceiling, and nothing else. A real bank would also ship a policy ceiling that applies before the customer sets one, and an operator console to lower it; this project deliberately has no bank-wide default, because a number invented here would look like a policy decision nobody made. A customer who has set no ceiling has none, and the screen says so instead of showing a figure.
- The card screen carries a demo "try a payment" panel. A customer never authorises their own card payment, and no real payment network is integrated; the panel exists so the international-use and limit rules can be seen refusing and approving real server responses instead of being taken on trust.
