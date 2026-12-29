
<div class="provenance">
<div>Repository: github.com/mohammedhany990/banking-system-spring-microservices</div>
<div>Code commit documented: {{commit}}</div>
<div>Date: {{date}}</div>
</div>

## 1. The system in one page

Hany Bank is a full-stack online banking application built as eight Spring Boot services behind a Spring Cloud Gateway, with an Angular 18 front end that runs in English and Arabic, PostgreSQL for storage, Redis for short-lived codes, and RabbitMQ for notifications. It covers the parts of a retail bank a back end has to get right: accounts with real account numbers and IBANs, deposits and withdrawals that cannot overdraw under concurrency, transfers with compensation and an optional emailed confirmation code, customer-set transfer ceilings, cards with a hashed PIN and a server-side authorisation policy, loans with repayment schedules, service requests, notifications, and an audit trail of security events.

The numbers in this report are counted from the source at the commit above, not estimated.

| | |
|:----------------|:------------------------------------------------------------|
| Business services | {{business_services}} ({{business_service_list}}) |
| Platform processes | {{platform_list}} |
| Controllers | {{controllers}} |
| HTTP endpoints | {{endpoints}} |
| Databases | {{databases}}, one per business service except admin |
| Tables | {{tables}} |
| Flyway migrations | {{migrations}} |
| Java tests | {{java_tests}}, in {{test_classes}} classes |
| Front-end screens | {{screens}}, English and Arabic |

The design question this codebase answers is a common one: how do you keep a bank's invariants when the data is split across services and there is no distributed transaction? The answer here is deliberate and repeated: one writer per fact, conditional single-statement updates for money, compensation instead of rollback across services, idempotency keys for retries, and an identity that is verified at every hop rather than trusted from a header.

## 2. Architecture

<div class="figure">
<img src="architecture.svg" alt="The service map">
<div class="caption">Service map</div>
</div>

The browser talks only to the Angular application, which nginx serves. nginx forwards the first path segment to the gateway (`/account-service/**` to `api-gateway:8888`), which keeps the front end free of a service catalogue: the Angular code calls its own origin and never needs to know which process answers.

**The gateway does two things and refuses to do more.** It verifies the access token's signature and expiry, and it strips identity headers a caller might have sent (`X-User-Name`, `X-User-Id`, `X-Customer-Id`, `X-User-Role`, `X-Internal-Service-Token`). It routes by service name through Eureka. It does not make authorisation decisions beyond "is there a valid token at all", because a rule enforced at the edge is a rule that a second caller can skip.

**Each service verifies the token itself** with the shared `security` module, which reads the same secret the user service signs with and builds a caller object from the claims. Ownership is decided where the row is: the account service compares the caller's customer id with the account's owner, the card service does the same for a card, and ADMIN bypasses ownership and nothing else. This is the single most important structural decision in the codebase; section 6 explains why.

**Discovery and configuration are Spring's**: every service registers with Eureka, the gateway routes by service id, and the config server serves `config-repo/` while each service also packages a `defaults.yml` so it can start when the config server is down. Precedence is environment, then local `application.yml`, then config server, then packaged defaults.

**The shared modules are libraries, not services**: `contract` holds the response envelope, `ApiFailure`, field failures and the page wrapper; `security` holds the token verifier, the caller context, the internal-call filter and request correlation. Both are plain jars with no Spring Boot application, so a service can be built and tested without them running anywhere.

### The request path, end to end

1. Angular calls `/transaction-service/api/v1/transactions/transfer` on its own origin with a bearer token.
2. nginx proxies to `api-gateway:8888` with the path intact.
3. `JwtAuthFilter` verifies the signature and expiry, strips identity headers, and rewrites the path to `/api/v1/transactions/transfer`.
4. The gateway resolves `transaction-service` in Eureka and forwards.
5. `IdentityFilter` in the transaction service verifies the token again and sets the caller. The controller asks the service, which asks `TransferLimitService` and, when the customer turned it on, `TransferConfirmationService` before any money moves.
6. The response is wrapped by the controller in `ApiResponse`, or by the failure advice in the same shape with a code.

## 3. Service responsibilities

Each service owns its data and its rules. No service reads another's database, and the only cross-service reads are HTTP calls through a Feign client with a timeout and a fallback.

| Service | Owns | Does not do |
|:----------------------|:-----------------------------------------------|:----------------------------------------------------|
| user-service | Users, password hashes, refresh tokens, TOTP secrets, audit log | Customer profile data, balances |
| customer-service | Customer profiles, cheque book requests, personal detail changes, support tickets | Authentication, money |
| account-service | Accounts, account numbers, IBANs, balances | Whether a customer exists, transfers |
| transaction-service | Transactions, beneficiaries, standing orders, bill payments, transfer ceilings, scheduled transfers, transfer confirmations | Balances: it asks the account service to debit and credit |
| card-service | Cards, PIN hashes, authorisations, card audit events | Account balances, customer records |
| loan-service | Loan applications, repayment schedules | Disbursement: there is no money movement on approval |
| notification-service | Notifications, email delivery | Who is allowed to see what |
| admin-service | The admin area's backend: overview, account-opening requests, customer files, loan decisions, audit, users and roles | Anything of its own: it owns no database and forwards the administrator's token |

Two boundaries are worth stating because they are easy to get wrong. The transaction service never writes a balance; it calls `POST /api/v1/accounts/{id}/debit` and the account service applies the conditional update that either succeeds or does not. And the card service never reads the user service's tables to find an email address; it asks the customer service.

`customer-service` grew beyond profiles in the service-request stage: cheque books, detail changes and tickets all belong to a customer's relationship with the bank, and splitting them into their own service would have added a hop without adding a boundary.

## 4. Data model

Seven databases, one for each service that owns data (the admin service owns none), {{tables}} tables and {{migrations}} Flyway migrations. The tables below are the ones a reviewer should look at first.

**user** (`users`, `refresh_tokens`, `audit_log`, `device_sessions`, `sign_in_attempts`) A user row holds the BCrypt password hash, the role (`CUSTOMER`, `ADMIN`), the TOTP secret (encrypted at rest) and its enabled flag. `device_sessions` is one row per sign-in: a label, the browser's time zone as a rough location, the address, first and last seen, and whether it has ended. `sign_in_attempts` is the history the settings screen shows, success or failure, with the device and the address behind each one. `refresh_tokens` stores a SHA-256 hash of the token, never the token, plus the id of the token that replaced it, which is what makes reuse detection possible: a rotated token that comes back is a stolen one, and the whole account's sessions are revoked in the same transaction that rejects it. `audit_log` records registration, sign-in success and failure, 2FA changes and password changes with the client IP.

**customer** (`customers`, `cheque_book_requests`, `support_tickets`, `ticket_replies`, `personal_details_changes`) The profile table holds the customer's name, username, email, phone and address. The three request tables share a shape: a reference, a status, a submitted timestamp, a decided timestamp and a reason, so the screen can show the same "what happened and why" for a cheque book, a detail change and a ticket.

**account** (`bank_accounts`) Account number, IBAN, type, balance, active flag, opening status. The account number is 17 digits: a two-digit type prefix, fourteen digits drawn at random, and a Luhn check digit. Drawn rather than counted, because a number in a line tells whoever holds it what its neighbours are. The IBAN is the Egyptian form, EG plus check digits plus the bank code plus the account number.

**transaction** (`transactions`, `beneficiaries`, `standing_orders`, `bill_payments`, `transfer_limits`, `scheduled_transfers`, `transfer_confirmations`) `transactions` is the money ledger: type, status, amount, both sides, description, an optional idempotency key with a unique constraint, and a reference. `transfer_limits` holds a customer's daily and monthly ceiling and the "ask me for a code" switch; a missing row means no ceiling. `transfer_confirmations` holds one challenge per requested transfer: salt, hash, attempts, expiry, used-at. The code itself is never stored.

**card** (`cards`, `card_authorisations`, `card_audit_events`) A card row holds the masked number, expiry, status, the PIN hash (PBKDF2, salted, 120,000 iterations), the wrong-attempt counter and lock time, the international-use switch, and the per-payment and period limits. `card_authorisations` is the ledger of payment attempts, approvals and declines, with the decline code, the amount, the currency, the rate and the EGP value.

**loan** (`loans`, `loan_repayments`) A loan row holds the principal, the term, the annual rate, the account it was taken on and the status; the monthly payment and the totals are computed by the calculator, not stored, so they cannot drift from it. Repayments are rows, not a generated document, so the schedule survives a recalculation.

**notification** (`notifications`) The message, its type, the customer it belongs to and its read state.

### Invariants the schema enforces

- A balance change is one conditional statement, `update bank_accounts set balance = balance - :amount where id = :id and balance >= :amount and active = true`. Zero rows updated means refused. Two concurrent debits cannot both see the same balance.
- A retried deposit, withdrawal or transfer with the same `Idempotency-Key` returns the original transaction because the key is unique in `transactions`.
- A transfer confirmation is single-use: `used_at` is set in the same transaction that accepts the code.
- A card payment is recorded before the money moves, so an approved payment that then failed to debit has a row explaining it.

## 5. Flows

### 5.1 Opening an account

Registration reaches the user service with no token, which is one of the few public paths. The user service creates the user, then creates the customer profile through the customer service with the internal service token, because at that moment there is no customer to authenticate. If the profile call fails, registration fails: a user without a profile cannot open an account and would be a broken login.

The customer then opens an account from the app. The account service generates the number and IBAN, sets the opening status (`OPEN` by default; `PENDING_REVIEW` when `banking.account-opening.requires-review` is on), and stores the balance at zero. A request that lands in review waits in the admin queue, where an administrator approves or rejects it with a reason; an account that has not been approved is inactive and cannot move money.

### 5.2 A transfer

1. The client posts amount, source account, destination account number, description, an optional `Idempotency-Key` and, when the customer requires it, a confirmation id and code.
2. The transaction service verifies the token, resolves the caller, and checks that the source account belongs to them.
3. `TransferLimitService.check` compares the amount against the customer's daily and monthly ceilings, if any, counting what has already been sent today and this month.
4. `TransferConfirmationService.requireValidCode` runs when the customer has the code switch on: the challenge must be open, unexpired, unused, under five attempts, and the submitted code must hash to the stored value with the stored salt. A matching code is marked used before the money moves.
5. The account service debits the source with the conditional update. A refusal ends the transfer with `INSUFFICIENT_FUNDS` and nothing has changed.
6. The account service credits the destination. If that call fails, the sender is credited back and the transaction is stored as `REJECTED`, with the reason. There is no distributed transaction; there is a compensation and a record that it happened.
7. The transaction is stored and the notification service is told through RabbitMQ, so a mail server that is slow does not slow the transfer.

### 5.3 Card authorisation

The card service is the only place a payment is authorised. A request carries card id, amount, currency and merchant.

1. The currency is converted at the configured demo rate; an unknown currency is refused with `CARD_CURRENCY_UNSUPPORTED` rather than guessed.
2. `AuthorisationPolicy.decide` applies the rules in the order a real issuer does: card status, expiry, international use for a non-EGP currency, per-payment limit, period limit against what has already been spent this day, week or month. Each refusal carries its own code.
3. A refusal is written to `card_authorisations` with the code and returned. Nothing else happens.
4. An approval is written as pending first, then the account is debited through the transaction service, then the row is marked approved. The order is deliberate: a balance that changed with no record is worse than a record that needs a retry.

The card screen's "try a card payment" panel is a demo control, labelled as one. In a real bank a merchant authorises the payment, not the customer; the panel exists so the rules can be seen refusing and approving real server responses.

### 5.4 Password reset

The request goes to the user service, which stores a six-digit code as a hash in Redis with a ten-minute life and a sixty-second resend cooldown, then asks the notification service to email it. The code is consumed by a Lua script: it checks the code, increments the attempt counter, and deletes the key on success or on the fifth failure, all in one atomic step, so two simultaneous attempts cannot both pass. The new password is BCrypt-hashed and every refresh token on the account is revoked, because a reset is the moment a stolen session should die.

## 6. Decisions and their reasons

**One response envelope, and the code is the contract.** Every endpoint answers `{success, code, message, data, errors}`. The front end never displays the server's English; it maps the code to a sentence in the reader's language. This keeps the API stable when the wording changes, and it means an Arabic screen is not a translated English screen.

**The token is verified in each service, not only at the gateway.** A gateway-only check is cheaper and wrong: anything that can reach a service inside the network skips it. Verifying twice costs a signature check and removes a whole class of "the request came from inside" assumptions.

**Identity is never read from a header a caller can set.** The gateway strips the identity headers, and no service uses them for an ownership decision. The one header a service trusts is the internal service token, and only when nothing else has identified the caller, which is how a scheduled job acts as the bank.

**Database per service, and compensation instead of distributed transactions.** Two-phase commit across seven databases would be slower, harder to operate, and would couple every service's availability to the others. A transfer is debit, credit, and a compensation that is recorded, so the system's failure mode is visible in the ledger rather than silent.

**Money changes through one conditional statement.** A read-modify-write in Java would be a race. The conditional update puts the check and the change in the same statement, and a 32-thread Testcontainers test asserts that concurrent debits never drive a balance negative.

**Different hashes for different secrets.** Passwords are BCrypt, because they are long, typed by people, and need a slow hash. Card PINs are PBKDF2 with 120,000 iterations, because four digits have almost no entropy and the hash has to be expensive. Transfer codes and refresh tokens are SHA-256 with a salt, because they are high-entropy and short-lived and the check has to be fast. Using one algorithm everywhere would have been simpler and worse.

**PIN attempts are counted in their own transaction.** A refused request that rolls back would roll back the counter too, and the lockout would never happen. The counter commits separately, which is why three wrong attempts lock the card for fifteen minutes.

**Flyway, with `ddl-auto=validate`.** The schema is a versioned artefact, and the application is not allowed to invent tables at startup. This is what makes the migrations meaningful: if code and schema disagree, the service refuses to start.

**Account numbers with a check digit, and a real IBAN.** A demo that invents plausible-looking account numbers teaches the wrong thing. Luhn and ISO 13616 are cheap to implement and make the format testable.

**A confirmation code the customer can switch on.** Requiring a code for every transfer would annoy the common case; never requiring one would leave the feature absent. Making it a customer setting keeps both, and the enforcement lives in the service, not the screen.

**Internal service token, checked at startup.** A service that starts without the secret can neither make nor accept internal calls, and the failure would appear later as a 403 that looks like somebody else's bug. Refusing to start turns a mystery into a message.

## 7. Trade-offs and gaps

- **Compensation is not a saga.** A transfer that fails at the credit step is compensated and recorded, but there is no retry queue that would finish it later. For a demo this is the honest stopping point; a real system would need a durable saga or an outbox.
- **The statement PDF is drawn by the transaction service, not by a report engine.** OpenPDF writes the pages and a small class over ICU4J shapes and orders the Arabic before the PDF sees it, because a PDF draws the glyphs it is given in the order it is given them. That covers the statement's own layout; a report with charts or arbitrary scripts would want a different tool.
- **No bank-wide transfer ceiling.** Ceilings are the customer's own. A policy ceiling with an operator console is a product decision this project does not invent.
- **Card numbers use a reserved demo prefix and payments are simulated through a labelled panel.** No network is contacted.
- **Billers are a fixed catalogue.** Money moves between rows in the same database.
- **Card currency rates are fixed demo values in configuration, not a market feed.**
- **Tests are unit and integration tests plus one browser journey.** There is no load test, no chaos test, and no contract test between services; the journey is what proves the services agree.
- **Scheduled work runs in-process.** Standing orders tick hourly and scheduled transfers once a minute, in the service that owns them. That is simple and fine for one instance; a second instance would need a lock or a leader election.
- **The browser journey runs in Chromium only.**

## 8. Testing

{{java_tests}} Java tests in {{test_classes}} classes. The ones that carry weight:

- `CardNumberGeneratorTest`: Luhn validity, uniqueness, expiry, the reserved prefix, and the Meeza/Amex prefix collision that the tests caught.
- `CardPinTest`: the hash verifies the right PIN, rejects the wrong one, and does not contain the PIN.
- `AuthorisationPolicyTest`: each rule in order, each decline code.
- `CardAuthorisationRepositoryTest`: the period spend query the limits depend on.
- `AccountRepositoryTest`: the conditional debit and credit, plus a 32-thread race asserting no negative balance (Testcontainers, runs where Docker is available).
- `LoanCalculatorTest`: the annuity payment, exact to the piaster.
- `JwtAuthFilterTest`: the gateway's public-path matching, including that a public path is matched exactly and not by prefix.
- `InternalCallFilterTest`: an internal call is recognised only when nothing else identified the caller, and a wrong secret changes nothing.
- `TotpServiceTest`: the RFC 6238 vector.
- `CustomerServiceAccessTest`, `SupportTicketServiceTest`, `RequestReferenceTest`: ownership rules, ticket transitions, reference generation.

The Playwright journey runs against the composed stack: register, open accounts, deposit, transfer with a code read out of the email, set ceilings, schedule a transfer, statement and CSV, issue a card, freeze it, refuse and approve a payment, apply for a loan and approve it as the admin, a standing order, a bill, a cheque book request, a support ticket, notifications, 2FA enrolment, dark theme, Arabic RTL and phone viewports. It is the only place where the services, the database, Redis, RabbitMQ and the front end are exercised together.

## 9. Code map

| Path | What is there |
|:------------------|:------------------------------------------------------------------|
| `contract/` | `ApiResponse`, `ApiFailure`, `FieldFailure`, `PageResponse` |
| `security/` | `TokenVerifier`, `IdentityFilter`, `CallerContext`, `InternalCallFilter`, `RequestCorrelationFilter` |
| `api-gateway/` | `JwtAuthFilter`, route configuration |
| `user/` | `AuthController`, `AuthService`, `JwtService`, `TotpService`, `PasswordResetService`, `AdminSeeder` |
| `customer/` | `CustomerService`, `ChequeBookRequestService`, `PersonalDetailsChangeService`, `SupportTicketService` |
| `account/` | `AccountService`, `AccountNumberGenerator`, `IbanGenerator`, `BankAccountRepository` |
| `transaction/` | `TransactionService`, `TransferLimitService`, `TransferConfirmationService`, `ScheduledTransferService`, `StandingOrderService`, `BillPaymentService`, `BeneficiaryService` |
| `card/` | `CardService`, `CardPin`, `AuthorisationPolicy`, `CardAuthorisationLedger`, `PinAttemptCounter`, `CardNumberGenerator` |
| `loan/` | `LoanService`, `LoanCalculator`, `RepaymentScheduleService` |
| `notification/` | `NotificationService`, RabbitMQ listener, `EmailService` |
| `frontend/` | Angular app: pages, `translate.service.ts`, guards, interceptors |

## 10. The migration that was edited

On 28 December, while fixing a dashboard widget, a Flyway migration that had already been released was changed in place. It looked like a small repair: one file, a few lines, the schema it described was right. It was the one thing that must never be done to a released migration. Flyway stores a checksum of every migration it has applied, and validates it on the next start, so every installation that had already run that version would refuse to start with "Migration checksum mismatch" and stay down until somebody intervened by hand.

The mistake was not ignorance of the rule. I knew an applied migration is immutable and chose the smaller edit anyway, which is the shape most such mistakes take: the cost of the wrong choice is paid by installations you cannot see, later.

What the repair looks like when it is done properly, and what this repository now does:

- The released file was restored byte for byte, and its checksum checked against the released one, not retyped from memory.
- The corrective change went into a new migration at the next free version, where a database that needs it picks it up and one that does not is unaffected.
- A database that somehow recorded the earlier bytes needs one `flyway repair`; the report says so rather than leaving it to be discovered.
- `db/migration-checksums.sh` records the checksum of every released migration and runs in CI before the build, so editing one, or adding one without recording it, turns the build red instead of somebody's installation.
- The incident itself is in `docs/STAGES.md`, where the next person will read it.

This report exists in the same spirit. Its numbers are counted from the source by `docs/report-facts.py` and substituted into `docs/Engineering-Report.md` by `docs/build-report.sh`, because a number typed into a document is a number that goes stale silently, exactly as this one did: the released PDF said 33 migrations while the tree had 35.

## Appendix: the {{endpoints}} endpoints

Grouped by controller, as declared in the source. The path is the controller's base path plus the method's path.

::: appendix
{{appendix}}
:::
