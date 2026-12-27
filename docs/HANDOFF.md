# Banking System — Work Log and Honest Status

> This log was written before Stage 1 and before the compose stack began generating its own secrets, and it describes the state at that time. Where it disagrees with `README.md` or with the code, the code is right: the gateway strips client-supplied identity headers and never injects one, each service verifies the token itself, and the signing secret comes from the environment or from the volume compose generates rather than from a variable you must supply.

## Done and verified (CI green)
- Build repaired (malformed user pom, missing lombok), Java 21 LTS, stable Spring Cloud 2025.0.0, GitHub Actions CI on every push.
- Auth (user-service): JWT secret from the environment, with a startup guard on its length, 15-minute access tokens, 30-day refresh tokens with rotation and reuse detection (all sessions revoked on reuse), BCrypt passwords, TOTP 2FA (RFC 6238, tested against the RFC vector), registration also provisions the customer profile, admin seeding via ADMIN_PASSWORD env.
- Gateway: validates JWT on every request except register/login/refresh/forgot-password/reset-password, strips client-supplied identity headers and the internal service token, and routes by service name. It does not inject an identity: since Stage 1 every service verifies the token itself and reads the caller from the claims.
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
- Angular 18 standalone app "Hany Bank" in frontend/: login/register with inline TOTP 2FA prompt, JWT interceptor, refresh-aware auth.
- Sidebar shell with English/Arabic toggle (RTL), dashboard (total balance, quick actions, recent transactions), accounts (open/activate/deactivate, detail with paged history + date filters + CSV statement download), transfers with saved beneficiaries, standing orders, bill pay, cards (issue/freeze/limit/block), loans (calculator, apply, repayment schedule), notifications center, settings (change password, TOTP 2FA setup with QR code, own audit trail), admin area (loan approval, paged audit log).
- All pages wired to the live gateway endpoints; builds cleanly (ng build).
- Dockerized: multi-stage node+nginx image, nginx proxies service paths to the gateway; compose serves it on port 4200. API base is environment-driven (dev points at localhost:8888, prod is same-origin).

## Docs
- README.md: setup, architecture, configuration, testing.
- docs/Engineering-Report.pdf: English engineering report (architecture, data model, flows, decisions, trade-offs).

## Real-browser journey (CI)
Playwright (Chromium) runs against the full docker compose stack through the nginx frontend: register, open two accounts, deposit, save beneficiary, transfer, statement and CSV download (account page and Statements page), issue and freeze a card, loan calculator and application, notifications (waits for real async delivery), standing order create + cancel, bill payment with history, 2FA setup with a computed TOTP code, logout, login through the TOTP challenge, admin login (CI-seeded ADMIN_PASSWORD) approving the pending loan, the user viewing the approved loan's 12-row repayment schedule, dark theme across dashboard/accounts/cards/loans, Arabic RTL with no horizontal scroll, 768px and 375px viewports with no horizontal scroll, and the mobile navigation drawer (opens, lists every page, navigates, closes). Screenshots are uploaded as the journey-screenshots artifact and were reviewed by hand.

## Mobile navigation
On screens <= 860px the sidebar becomes an off-canvas drawer: a hamburger button in the sticky topbar opens it, a backdrop click, the close button, or any nav link closes it, and the closed drawer is visibility:hidden so it cannot cause horizontal scroll. The topbar shows the brand on mobile; the user name hides under 481px so the topbar never overflows.

Bugs the journey found and fixed: forms had no default account so Submit stayed disabled, beneficiaries never stored an account id (now resolved by a new /bank-accounts/resolve endpoint, which returns only id, number and active flag), loan, account, customer and user Feign calls dropped the caller identity and got 403, stale success messages after switching transfer mode, RTL amounts rendering as "100.00-", low-contrast card text, an empty Balance after column, an alarming-looking 2FA prompt. Later journey additions found two more: loan list endpoints threw on empty results (red error banners for new users and an unusable empty admin queue; they now return empty lists), and the repayment schedule rendered blank amounts and statuses because the MapStruct mapper matched no fields by name between LoanRepayment (id/amount/isPaid) and RepaymentScheduleDto (repaymentId/amountDue/status); the mapper now maps them explicitly and derives status as PAID/OVERDUE/PENDING, and the journey asserts schedule amount + status so it cannot regress silently. Screenshot steps let drawer and theme transitions settle before capturing.

## Not covered
- Only Chromium; no Firefox or Safari.
- Viewports checked: 1280, 768, 375 (no horizontal scroll); other sizes unchecked.
- Dark theme is screenshot-checked on dashboard, accounts, cards and loans; other pages share the same tokens but are not individually captured in dark.
- Email delivery is not exercised in CI; notifications are verified in-app only.
- No load or security penetration testing. Services remain reachable directly inside the compose network.
- Notification timestamps are shown as stored (UTC).
