# Banking System — Work Log and Honest Status

## Done and verified (CI green)
- Build repaired (malformed user pom, missing lombok), Java 21 LTS, stable Spring Cloud 2025.0.0, GitHub Actions CI on every push.
- Auth (user-service): JWT secret from environment with a startup guard (BANKING_DEV_MODE for local only), 15-minute access tokens, 30-day refresh tokens with rotation and reuse detection (all sessions revoked on reuse), BCrypt passwords, TOTP 2FA (RFC 6238, tested against the RFC vector), registration also provisions the customer profile, admin seeding via ADMIN_PASSWORD env.
- Gateway: validates JWT on every request except register/login/refresh, strips client-supplied identity headers and injects X-User-Id / X-Customer-Id / X-User-Role from the token.
- Ownership: bankaccount / transaction / card enforce that the caller owns the account/card (403 otherwise); admin bypass.
- Money: balances change only through atomic single-statement debit/credit in bankaccount (no absolute-balance endpoint). Withdraw bug fixed (was recorded as DEPOSIT, no balance check). Transfer debits sender, credits receiver, compensates the sender if the credit fails. Idempotency-Key header supported on deposit/withdraw/transfer (unique column). Testcontainers 32-thread race test proves concurrent debits never drive a balance negative (runs on CI where Docker exists).
- History/statements: paged transaction history with date filters, CSV statement export.
- Cards: ownership checks, freeze/unfreeze, per-card spending limit, card numbers masked in responses, CVV no longer stored, SecureRandom, Luhn check-digit bug found and fixed by unit tests.
- Notifications: RabbitMQ consumer retries 3x with backoff, then dead-letters to notification.dlq. HTML emails when NOTIFICATION_EMAIL_ENABLED=true (Mailhog in compose for local). In-app notifications always stored.
- docker-compose rebuilt: one network, correct credentials, all services on Eureka, Mailhog, multi-database Postgres init.

## Still open
- Loan service: ownership checks, loan calculator endpoint, repayment scheduling (exists partially, needs verification).
- Beneficiaries (saved transfer recipients) and scheduled/standing orders.
- Bill payment.
- Audit trail (who did what, when).
- Admin back-office endpoints (user/account management beyond current admin-only list).
- Angular frontend (in progress): auth with 2FA, dashboard, accounts, transfers, cards, loans, notifications, statements, admin area; English + Arabic.
- README and English PDF documentation.
- End-to-end compose smoke test on CI.
- Known limitation: Feign calls between services trust the gateway-injected headers; services are still network-reachable directly in compose (documented; acceptable for a portfolio deployment behind the gateway).
