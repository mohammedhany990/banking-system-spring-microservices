# Banking System — Work Log and Honest Status

## Done and verified (CI green)
- Build repaired (malformed user pom, missing lombok), Java 21 LTS, stable Spring Cloud 2025.0.0, GitHub Actions CI on every push.
- Auth (user-service): JWT secret from environment with a startup guard (BANKING_DEV_MODE for local only), 15-minute access tokens, 30-day refresh tokens with rotation and reuse detection (all sessions revoked on reuse), BCrypt passwords, TOTP 2FA (RFC 6238, tested against the RFC vector), registration also provisions the customer profile, admin seeding via ADMIN_PASSWORD env.
- Gateway: validates JWT on every request except register/login/refresh, strips client-supplied identity headers and injects X-User-Id / X-Customer-Id / X-User-Role from the token.
- Ownership: bankaccount / transaction / card / loan enforce that the caller owns the resource (403 otherwise); admin bypass.
- Money: balances change only through atomic single-statement debit/credit in bankaccount (no absolute-balance endpoint). Withdraw bug fixed (was recorded as DEPOSIT, no balance check). Transfer debits sender, credits receiver, compensates the sender if the credit fails. Idempotency-Key header supported on deposit/withdraw/transfer (unique column). Testcontainers 32-thread race test proves concurrent debits never drive a balance negative (runs on CI where Docker exists).
- History/statements: paged transaction history with date filters, CSV statement export, admin-only cross-account search.
- Cards: ownership checks, freeze/unfreeze, per-card spending limit, card numbers masked in responses, CVV no longer stored, SecureRandom, Luhn check-digit bug found and fixed by unit tests (plus a Meeza/Amex prefix collision caught by CI).
- Loans: ownership checks, admin-only approve/reject/mark-paid, annuity calculator endpoint (unit-tested exact payment math), repayment schedule generated on approval.
- Beneficiaries: save/list/delete transfer recipients per customer.
- Standing orders: weekly/monthly schedules with an hourly executor, per-order failure counting, idempotent per execution date.
- Bill payment: biller catalog (electricity/water/internet/mobile), Idempotency-Key supported, recorded history.
- Audit trail: registration, login success/failure, TOTP changes and password changes recorded with IP; users read their own trail at /api/v1/audit/me, admins query the full paged log.
- Notifications: RabbitMQ consumer retries 3x with backoff, then dead-letters to notification.dlq. HTML emails when NOTIFICATION_EMAIL_ENABLED=true (Mailhog in compose for local). In-app notifications always stored.
- Config management: new config-server service (Spring Cloud Config, port 8889) serves config-repo/ (native profile). Every service imports optional:configserver with a packaged defaults.yml fallback, so services still start without it. Precedence: environment variables > local application.yml > config server > defaults.yml. Verified locally: config-server serves per-service config, the gateway boots through it and boots from defaults.yml when it is down.
- Environment workflow: .env.example documents every variable; .env is gitignored; compose reads .env automatically. No real secrets in the repo.
- docker-compose rebuilt: one network, correct credentials, all services on Eureka, config-server with healthcheck (services wait for it), Mailhog, multi-database Postgres init.
- Fixed a latent packaging bug: no module declared spring-boot-maven-plugin, so every service jar was non-executable; all jars now repackage correctly. Dockerfiles build from the repo-root context so the parent pom resolves.

## Angular frontend (pages done, build green)
- Angular 18 standalone app "Nile Bank" in frontend/: login/register with inline TOTP 2FA prompt, JWT interceptor, refresh-aware auth.
- Sidebar shell with English/Arabic toggle (RTL), dashboard (total balance, quick actions, recent transactions), accounts (open/activate/deactivate, detail with paged history + date filters + CSV statement download), transfers with saved beneficiaries, standing orders, bill pay, cards (issue/freeze/limit/block), loans (calculator, apply, repayment schedule), notifications center, settings (change password, TOTP 2FA setup with QR code, own audit trail), admin area (loan approval, paged audit log).
- All pages wired to the live gateway endpoints; builds cleanly (ng build).
- Dockerized: multi-stage node+nginx image, nginx proxies service paths to the gateway; compose serves it on port 4200. API base is environment-driven (dev points at localhost:8888, prod is same-origin).

## Docs
- README.md: setup, architecture, configuration, testing.
- docs/Banking-System-Documentation.pdf: English technical documentation (Markdown source: docs/DOCUMENTATION.md).

## Still open
- e2e compose smoke job added to CI; first run pending verification.
- Optional polish pass on frontend visuals.
- Known limitation: Feign calls between services trust the gateway-injected headers; services are still network-reachable directly in compose (documented; acceptable for a portfolio deployment behind the gateway).
