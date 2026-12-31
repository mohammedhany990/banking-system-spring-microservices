# Hany Bank

Hany Bank is a full-stack online banking demo: eight Spring Boot services behind a Spring Cloud Gateway, an Angular 18 front end that runs in English and Arabic, and PostgreSQL, Redis and RabbitMQ underneath. It is built as a reference for the parts a banking back end has to get right: an identity verified at every hop, money that cannot be double-spent, a card payment authorised by rules the server owns, and schema changes that adopt a database which already holds data.

<p align="center">
  <img src="docs/screenshots/18-dark-dashboard.png" alt="Hany Bank dashboard in the dark theme" width="880">
</p>

## What runs

| Process | Port | What it owns |
|---|---|---|
| `frontend` | 4200 | Angular 18 app served by nginx, which forwards `/<service>-service/**` to the gateway |
| `api-gateway` | 8888 | Token verification, header stripping, routing by service name |
| `user-service` | 8087 | Users, login, tokens, 2FA, password reset, device sessions, sign-in history, security notices, audit trail |
| `customer-service` | 8081 | Customer profiles, cheque book requests, personal detail changes, support tickets |
| `account-service` | 8082 | Accounts, account numbers, IBANs, balances |
| `transaction-service` | 8083 | Deposits, withdrawals, transfers with their confirmation codes, transfer ceilings, scheduled transfers, history, statements as CSV and as PDF, beneficiaries, standing orders, bills |
| `card-service` | 8085 | Card issuing, PIN, controls, authorisation, limits, activity |
| `loan-service` | 8084 | Loan applications, calculator, repayment schedules |
| `notification-service` | 8086 | In-app inbox and email, consumed from RabbitMQ |
| `admin-service` | 8088 | The admin area's backend. Owns no database: reads and writes through the services that own the data, forwarding the administrator's token so each one checks the role itself |
| `eureka-server` | 8761 | Service registry |
| `config-server` | 8889 | Serves `config-repo/` to every service |

Two modules are shared libraries rather than processes: `contract` (the response envelope, `ApiFailure`, `PageResponse`) and `security` (token verification, the caller context, the internal-call filter, request correlation).

The admin service is the one service with no database of its own. It is a client of the others and forwards the administrator's token, so the role check happens where the row lives, in account, customer and loan, rather than in a screen.

## Architecture

<p align="center">
  <img src="docs/architecture.svg" alt="Service map: browser, gateway, eight services, and the infrastructure they run on" width="1000">
</p>

### How a request travels

1. The Angular app calls its own origin. nginx matches the first path segment against the service names and proxies to the gateway: `/account-service/api/v1/accounts` reaches `api-gateway:8888`.
2. The gateway verifies the access token's signature and expiry. It removes any `X-User-Name`, `X-User-Id`, `X-Customer-Id` or `X-User-Role` the caller sent, and it removes `X-Internal-Service-Token` as well, so a client cannot pass off an identity of its own choosing or borrow the bank's own identity. The open paths are exact matches: registration, login, refresh, the two password-reset calls, and the two actuator endpoints a health check needs. The API documentation and the metrics scrape are not among them: see [Developer endpoints](#developer-endpoints).
3. The gateway forwards to a service it names itself, from a route table in its own configuration, with the prefix removed, so `account-service` receives `/api/v1/accounts`. It does not build routes out of the registry, so registering an instance under an existing service name buys an attacker nothing.
4. The service verifies the same token again with the shared secret (`TokenVerifier`) and builds the caller from the claims. The gateway's headers are not what the decision rests on. Every ownership check compares that caller with the row being read or written; `ADMIN` bypasses the ownership check and nothing else.
5. Calls the bank makes to itself, with no customer behind them, carry `X-Internal-Service-Token` and are recognised by `InternalCallFilter` as the `SERVICE` role. That covers registration creating a customer before the customer can sign in, and the scheduled run of a transfer. A service refuses to start without that secret, because a missing one would surface later as a 403 that looks like somebody else's bug; compose generates it on first start if you do not supply it.
6. A failure comes back in one shape with a stable code. The Angular client maps the code to a sentence in the reader's language.

### The response contract

Every endpoint in every service answers with the same envelope:

```json
{
  "success": true,
  "code": "OK",
  "message": "Account retrieved successfully.",
  "data": {
    "id": 12,
    "customerId": 4,
    "accountNumber": "01100000000000016",
    "iban": "EG3800100000000000000016",
    "balance": 2500.00,
    "accountType": "SAVINGS",
    "active": true,
    "openingStatus": "OPEN",
    "decisionReason": null
  },
  "errors": null
}
```

The field names above are the fields `AccountDto` returns; the values are an example. A failure uses the same envelope:

```json
{
  "success": false,
  "code": "INSUFFICIENT_FUNDS",
  "message": "There is not enough money in the account.",
  "data": null,
  "errors": null
}
```

and a rejected body adds one entry per field, so the client can put a message under the right input without reading English:

```json
{
  "success": false,
  "code": "VALIDATION_FAILED",
  "message": "Some fields are invalid",
  "data": null,
  "errors": [{ "field": "amount", "code": "FIELD_INVALID", "message": "must be greater than 0" }]
}
```

`code` is the contract. The English `message` is for logs and for clients with no mapping; a screen never shows it. The front end turns the code into a key (`error.insufficient_funds`) and looks the sentence up in its own English or Arabic table. Seventy-three codes, each with a sentence in both the English table and the Arabic one.

## Run it from a clean checkout

Requirements: Docker with the compose plugin, and enough memory for eleven JVMs plus PostgreSQL, Redis and RabbitMQ. That is several gigabytes free; a laptop that is already running other containers will struggle.

Before the first start, copy `.env.example` to `.env` and set `DB_PASSWORD`, `RABBITMQ_PASSWORD` and `REDIS_PASSWORD`.

```bash
git clone https://github.com/mohammedhany990/banking-system-spring-microservices.git
cd banking-system-spring-microservices
cp .env.example .env
bash scripts/check-env.sh && docker compose up --build
```

`check-env.sh` runs before Docker starts. It prints every missing datastore password, repository-published secret, and supplied secret shorter than 32 characters, then stops before the stack starts if it finds a problem. Set `ADMIN_PASSWORD` to a value you choose; `12345678` is refused. If you leave it empty, the stack generates a password and stores it in the `banking-secrets` volume. Retrieve it with the command shown below.

The three datastore passwords are required: PostgreSQL, RabbitMQ and Redis each need a password before they start, so the repository cannot provide one. Everything else needs no `.env` value. On the first start a `secrets-init` service generates the secrets the repository cannot ship with, the JWT signing secret, the internal service token, the token the notification service checks, the authenticator encryption key, and the email-verification hash key. It writes them into the `banking-secrets` volume, and every service reads them from there. A restart keeps the same secrets, so tokens already issued stay valid.

To set your own values, copy `.env.example` to `.env` and fill them in. Supplied security secrets must be at least 32 characters. The stack refuses values this repository publishes: anything starting `change-me` or `banking-dev-mode-insecure-`, and the old `banking-internal-dev-token` and `local-internal-notification-token` values.

| Variable | What it does |
|---|---|
| `JWT_SECRET` | Signs and verifies every access token. Empty means generate one on first start. |
| `INTERNAL_SERVICE_TOKEN` | The secret one service presents to another when it calls on the bank's own business. Empty means generate one. |
| `INTERNAL_NOTIFICATION_TOKEN` | The secret a service presents when it asks the notification service to send an email. Empty means generate one. |
| `TOTP_SECRET_KEY` | Encrypts the authenticator setup keys the user service stores. At least 32 characters; empty means generate one on first start, and changing it makes the enrolments already stored unreadable. |
| `ADMIN_USERNAME` / `ADMIN_EMAIL` | The operator's login. An operator that already exists is moved to this login on boot; its password is never touched. |
| `ADMIN_PASSWORD` | The operator's password. Set a value you choose; `12345678` is refused. Leave it empty to generate one on first start, then retrieve it from the `banking-secrets` volume with the command below. |
| `ADMIN_PASSWORD_RESET` | Off. Set it to `true` for one start to set the existing operator's password from `ADMIN_PASSWORD`, then turn it off again. |

| `RABBITMQ_PASSWORD` | The broker's password. Required, for the same reason as `REDIS_PASSWORD`. |
| `EMAIL_VERIFICATION_HASH_KEY` | Keys the hash of the six-digit code that confirms a new account's email. At least 32 characters; empty means generate one on first start. Its own secret on purpose: rotating it invalidates the codes in flight and nothing else. |
| `REDIS_PASSWORD` | Redis, which holds the password-reset codes. Required: the stack refuses to start while it is empty, because the cache needs the password before it starts and a value written here would be a value everyone can read. |
| `NOTIFICATION_EMAIL_ENABLED` | `true` by default, so mail goes to Mailhog. |
| `MAIL_HOST` / `MAIL_PORT` | SMTP server (Mailhog locally). |
| `ALLOWED_ORIGINS` | CORS origins on the gateway. |
| `DB_USERNAME` / `DB_PASSWORD` | PostgreSQL credentials. `DB_PASSWORD` is required, for the same reason as `REDIS_PASSWORD`. |

### Accounts you can sign in with

| Who | Signs in at | Sign in with | Password |
|---|---|---|---|
| Operator (the operations console) | `/admin/login` | `admin@admin.com` | generated on first start, or your `ADMIN_PASSWORD` |
| Customer | `/login` | create one on `/register` | what you choose |
| Demo customer, after the seed below | `/login` | `nour.hassan@hanybank.example` | `Demo!Pass123` |

A customer signs in with their email address and password; the sign-in screen asks for nothing else.
Registering does not sign anyone in: the account is created waiting for its address to be confirmed,
the code lands in Mailhog at http://localhost:8025, and the confirmation screen is what opens the
session. Until then a sign-in with the right password is refused with `EMAIL_NOT_VERIFIED`.
There is no username to remember, and no separate username field on the registration form.

The operator account is created by the user service on first boot. Set `ADMIN_PASSWORD` in `.env` to a password you choose; `12345678`, which the repository published, is refused. If `ADMIN_PASSWORD` is empty, the stack generates a password and stores it in the `banking-secrets` volume; retrieve it with the command below. An operator that already exists keeps its password, and the value is never re-applied on later boots. Set `ADMIN_PASSWORD_RESET=true` for one start if you need to change an existing password. Change `ADMIN_USERNAME` and `ADMIN_EMAIL` to move the login; the account is moved rather than a second operator appearing beside it.

Only three things answer on your machine: the app on 4200, the gateway on 8888, and the infrastructure on loopback addresses (`127.0.0.1`) so a database client can reach Postgres and nothing on the network can. The eight services publish no host ports at all; they are reachable by container name inside the compose network.

Redis and RabbitMQ are part of the stack, not optional extras. Redis holds the six-digit codes: the one that confirms a new account's address, and the one that resets a password. ten-minute life, sixty-second resend cooldown, and five wrong attempts destroy it, all inside Lua scripts so two requests cannot race. The confirmation code has the same life and cooldown, five wrong guesses retire it, guesses are counted per account and per address, and a resend replaces the code it supersedes. Neither code is stored as digits: each is kept as a hash under its own secret. RabbitMQ carries notification messages: the consumer retries three times with backoff and republishes to `notification.dlq` when it gives up, so a mail server that is down does not lose the in-app notification.

Once it is up:

| | |
|---|---|
| Banking app | http://localhost:4200 |
| API gateway | http://localhost:8888 |
| Eureka | http://localhost:8761 |
| Config server | http://localhost:8889 (for example `/user-service/default`) |
| Mailhog | http://localhost:8025 |
| RabbitMQ console | http://localhost:15672 |

Email is delivered by default, into MailHog rather than out of the machine: the code that confirms a new account's address, the transfer confirmation code, the password reset code and every notice a customer gets land at http://localhost:8025 while you run locally. Nothing leaves the computer.

There is one seeded account, the operator: the email `admin@admin.com` and a password nobody can guess from this repository. The first start generates it and keeps it in the `banking-secrets` volume; read it with

```
docker compose run --rm --entrypoint cat secrets-init /run/banking-secrets/admin_password
```

Sign-in takes an email address, never a username. The operator signs in on the operations console at `http://localhost:4200/admin/login`, not on the customer site. The user service creates the operator on first boot and never re-applies a stored password on a later boot; set `ADMIN_PASSWORD` in `.env` before the first start to choose the password yourself, or `ADMIN_PASSWORD_RESET=true` for one start to change an existing one. No customer is seeded by the stack itself; register one from the app and open an account, or run the demo seed below to get a bank that already has seven months of history in it.

## Demo dataset

A fresh clone shows an empty bank until somebody registers. The demo seed fills it with the state of a bank that has been open for seven months: nine customers with Egyptian names, twenty accounts, seven months of salary, rent, bills, card spending, ATM withdrawals, transfers and loan installments, twelve cards across every state, seven loans from pending to paid, standing orders, beneficiaries, service requests, notifications, and an audit trail of the approvals and the freeze an operator would recognise.

The figures are fixed rather than random: the same amounts on the same days of every month, so the screenshots in this README are what the seed produces. Dates hang off the day you run it, so the history always ends today and the next salary is always ahead.

| | |
|---|---|
| Seed a stack that has no customers | `bash scripts/demo-seed.sh` |
| Wipe every customer and seed again | `bash scripts/demo-reset.sh` |
| Prove the seeded state through the API | `bash scripts/demo-proof.sh` |

`demo-reset.sh` deletes every customer, account, card, loan, movement, notice and audit row the stack holds and then writes the demo set, so whatever a run of the end-to-end journey left behind is gone. It leaves the operator, the loan products and the schema alone. The `e2e-smoke` job runs it after the journey and photographs the result, which is where the screenshots below come from.

The demo customer is Nour Hassan Elsayed, a software engineer in Nasr City: a current account his salary lands in on the 25th, a savings account he moves money into every month, one personal loan three installments in, one debit card, and rent, bills and groceries going out between. Sign in as `nour.hassan@hanybank.example` with `Demo!Pass123`.

The dataset also holds the work an operator should find waiting: a savings account application from Omar Khaled, a pending loan application from Fatma Ali Elgendy, an account frozen under a court order (Sara Tarek, whose card is frozen with it), a loan overdue by one installment, a blocked card, an expired card and a cancelled one. Every movement is posted twice in the ledger the same way the services post it, so the treasury figures and the balances agree.

## Features

**Accounts**

- Register with a name, an email and a password, and get a six-digit code by email. Nothing is signed in until that code comes back: registering issues no access token, no refresh token and no cookie, and a sign-in with the right password on an unconfirmed address is refused. A wrong code, an expired code and too many guesses each answer with their own message; guesses are counted per account and per address, and a resend waits out its cooldown and replaces the code before it.
- Open a savings or current account, one per type per customer.
- A 17-digit account number (two-digit type prefix, fourteen random digits, Luhn check digit) with an Egyptian IBAN in the ISO 13616 form. The digits are drawn rather than counted up, so holding one number says nothing about the next.
- A payer can check an account number before sending and get back a masked name, the last four digits and whether the account is active. The lookup is rate limited to twenty a minute, which costs a customer nothing and makes a sweep impractical.
- Activate and deactivate an account.

**Money**

- **Money enters through the teller, never from the customer's own screen.** There is no customer endpoint that credits a balance: `POST /api/v1/transactions/deposit` is gone, and the account service refuses a credit from anyone but the bank itself. A deposit is an operator operation in the admin area: the operator finds the account, chooses where the money came from (cash at the branch, a cheque, an incoming transfer), enters the amount and the reference of the money, and posts it. See [Teller deposits and the ledger](#teller-deposits-and-the-ledger).
- Withdraw and transfer. A balance only ever changes through a single statement that also carries the condition: `update bank_accounts set balance = balance - :amount where id = :id and balance >= :amount and active = true`. A debit that would overdraw updates no row and is rejected, so two concurrent withdrawals cannot both succeed on the same money.
- Transfers between own accounts and to any account number, resolved by the account service. If the credit side fails, the sender is credited back and the transfer is recorded as rejected.
- Looking an account number up is two different questions. A signed-in payer checking a payee gets the holder's name masked and the last four digits, never the account; the bank's own services ask through an endpoint that needs the internal secret and gets the account itself, because money is about to move into it. One caller asking for many numbers in a row is refused with `TOO_MANY_LOOKUPS`.
- `Idempotency-Key` on deposit, withdraw and transfer: a retried request returns the original transaction instead of moving money twice.
- The rule every money path here follows: the row that carries the key is written before anything moves, and a refused attempt gives the key back. A row written first is what stops a repeat crediting or debiting twice; the key handed back is what lets the customer or the teller try the same request again after a failure, instead of being answered for ever with the refusal.

**Transfer controls**

- Customer-set daily and monthly ceilings, enforced in the transaction service before the sender is debited, with what is left of each ceiling shown next to the form.
- An optional confirmation code: with it switched on, every transfer needs a six-digit code emailed to the customer, ten-minute life, five attempts, one use, and only a salted hash stored.
- Scheduled transfers, sent by a scheduler that runs once a minute, separate from standing orders.
- A transfers list and an upcoming-payments view for the dashboard.

**History and statements**

- Paged transaction history with date filters.
- CSV export for a chosen period.
- A statement PDF the bank renders on the server, in the customer's language, beside the printable page: opening and closing balance, every row with its running total, and a footer that says when it was produced and which page it is.
- The Arabic in that PDF is shaped and ordered before it reaches the PDF library, so the letters join and the lines read right to left while Latin references and numbers keep their own order.

**Payments**

- Saved beneficiaries, validated against the account service before they are stored.
- Standing orders, weekly or monthly, run by an hourly scheduler that records one execution per date.
- Bill payment against a fixed biller catalogue (electricity, water, internet, mobile), with the biller, reference and amount confirmed on screen before it charges, a ceiling on a single bill, and payment history.

**Cards**

- Issue a debit, credit, payroll or prepaid card on an account, on Visa, Mastercard, Amex, Discover or Meeza.
- A PIN stored as a salted PBKDF2 hash (120,000 iterations, SHA-256), never returned by any endpoint, changed only with the current PIN, and locked for fifteen minutes after three wrong attempts.
- Freeze, unfreeze, replace, block, cancel, and set per-payment and per-period limits.
- International use is a stored switch, off by default.
- One authorisation point for every card payment: status, expiry, international use, then the per-payment and period limits, decided on the server from the stored card, with the decision recorded in an activity list that includes the declines.
- Numbers are Luhn-valid and start with a reserved demo prefix, so the demo cannot mint a number that looks like a real card; the number is masked in every response and the CVV is never stored.

**Loans**

- Four loan products, each carrying the amount range, the term range and the annual rate the bank sets. An application names a product and takes its rate: a rate sent in the request is ignored, so nobody can borrow at zero.
- Annuity calculator, exact to the piaster, quoting at the bank's own rate for that amount and term.
- Apply, then approve or reject as an administrator.
- Approval pays the loan out in the same step: the money is credited to the customer's account and a real transaction row is written for it, under an idempotency key, so a retry cannot pay twice.
- A repayment schedule is generated on approval, one installment a month from the payout date.
- The customer repays an installment from an account of their own. The money leaves that account, a repayment transaction is written, and the schedule records what was paid and when. An account that cannot cover the installment is refused before anything moves.
- The status follows the installments: `ACTIVE` while the next one is still ahead, `OVERDUE` once one passes its due date, `PAID` when the last one is settled. Every read and a nightly sweep keep it true, and no endpoint can mark a loan paid by hand.
- Only an application still under review can be cancelled. A loan that has been paid out can never be cancelled, so no installment is ever orphaned.

**Service requests**

- Cheque book requests with a reference and a status: submitted, approved, issued, rejected, cancelled. A book is 25, 50 or 100 leaves, and a refusal comes with its reason.
- Personal detail changes the customer proposes and the bank decides.
- Support tickets with replies from both sides and a status that moves open, in review, resolved, closed.

**Security**

- Registration and login, with 15-minute access tokens and 30-day refresh tokens.
- Refresh rotation with reuse detection: a rotated token that comes back revokes every session on the account.
- TOTP two-factor authentication (RFC 6238) with QR enrolment. Starting, confirming or turning it off asks for the current password as well as the token, so a stolen session cannot rebind two-step sign-in to another authenticator. The setup key is stored encrypted (AES-256-GCM under `TOTP_SECRET_KEY`, generated by compose like the other secrets), and a row written before that change is sealed on the service's next start.
- Password reset by email code, single-use and attempt-limited in Redis.
- BCrypt password hashes, `CUSTOMER` and `ADMIN` roles, and an audit trail of registrations, logins, failures, 2FA changes and password changes with the client IP.
- Device sessions: every sign-in opens one with a label, the browser's time zone as a rough location, the address and the last time it was seen. The customer sees them all, ends one, or ends every other session in one action.
- Sign-in history: every attempt, success or failure, with the device and the address behind it.
- A security notice in the inbox and by email when something sensitive changes: password, two-factor, a new device, a session ended.
- Changing the password ends every other session on the account, and an administrator changing a role or status ends every session on that account.
- Two-factor changes ask for the password first, and the authenticator setup key is encrypted at rest rather than stored as written.
- The sign-in rate limit counts sign-in attempts only: the app's own `/auth/me` calls are not counted, so a customer who leaves the dashboard open does not lock themselves out.

**Admin area**

- Its own backend and its own frame in the app: overview, the account applications a customer has submitted with a review step, an approval that opens the account and a rejection with the reason the customer reads, customer files with a status change, loan decisions, the audit log across services, and users with their role and status.
- A route guard hides the pages, and the service that owns the row checks the role, so a customer who reaches the URL is refused by the service rather than shown an empty page.

**Notifications**

- In-app inbox with an unread count, read one and read all, and every notice dismissible with its X or thrown off the screen.
- One bilingual email template for every message the bank sends, written in the customer's language as recorded on their profile, with the code in its own block so it reads correctly inside an Arabic sentence.
- A scheduled transfer that fails sends a notice with the reason and the masked destination instead of failing quietly.
- Email over SMTP, on by default into MailHog locally.
- Every message goes through RabbitMQ, so the service that caused it does not wait for the mail server.

**Front end**

- Twenty-three screens: fourteen for the customer, six for the administrator, three public. English and Arabic with a real RTL layout, light and dark themes, working from 375 px to a desktop.
- An admin area for loan decisions and the audit log, behind both a route guard and the server-side role check. The server carries admin endpoints the screen does not use yet, such as the full account list.

## Teller deposits and the ledger

Every movement of money is written twice, on both sides, in one entry: the treasury account is debited and the customer account is credited, or the other way round, for the same amount. `ledger_entries` holds the entry and `ledger_postings` its two legs, and the database refuses anything else: a deferred constraint trigger checks at commit that an entry carries exactly two legs of equal amount, and a second trigger makes a posting append-only. A code path that never heard of the rule still cannot store an unbalanced posting.

| Where the money came from | Treasury account debited |
| --- | --- |
| Cash at the branch | `CASH-AT-BRANCH` |
| A cheque paid in | `CHEQUE-CLEARING` |
| An incoming transfer | `INCOMING-TRANSFER-CLEARING` |
| A loan paid out | `LOANS-RECEIVABLE` |
| A withdrawal | `CASH-AT-BRANCH` (credited) |
| A bill paid | `BILLERS-CLEARING` (credited) |

- **The deposit is reserved, then posted.** The row is written as `PENDING` under the operator's `Idempotency-Key` before any money moves, so a repeated key can never credit twice; the account is credited; then the row and the ledger entry are committed in one transaction. If the credit fails the row is `REJECTED`; if the posting fails the credit is reversed and the row is `REJECTED`. A refused row is kept as the record of the attempt and gives the operator's key back, so the retry posts a new row rather than being answered with the refusal.
- **The customer sees where the money came from.** A deposit row carries its source, the operator's reference and the operator, on the statement page, in the CSV (`Source`, `Source reference`) and on the PDF under the type, and the customer cannot reverse it.
- **A reversal is its own operator operation.** It needs a reason, posts the opposite entry, marks the original `REVERSED`, and is refused a second time by a partial unique index on `reversal_of_id`. If the money has been spent, the account service refuses the debit and the reversal does not post.
- **The account balance is the projection, and the ledger is the record.** The ledger's customer-side sum for an account is proven equal to the account service's balance in CI, after a real transfer, a real cheque deposit and sixteen concurrent cash deposits.
- **Concurrency is proven twice.** `TellerDepositConcurrencyIT` posts eighty deposits across sixteen threads against a real PostgreSQL (Testcontainers) and asserts the credited total, the ledger total and that every entry carries two equal legs; it also races one request key from eight threads and asserts exactly one posting. The CI stack then does the same over HTTP against the running bank, and refuses a one-sided entry and an edit to a posting with the database's own words.

## Security

- **Every service verifies the token itself.** `TokenVerifier` in the shared `security` module checks the signature and expiry with the same secret the user service signs with, and builds the caller from the claims. The gateway also verifies, but a service does not take the gateway's word for who is calling.
- **The caller is never read from a header.** The gateway strips `X-User-Name`, `X-User-Id`, `X-Customer-Id`, `X-User-Role` and `X-Internal-Service-Token` from the incoming request. The only header a service trusts is the internal token, and only when nothing else has identified the caller, which is how a scheduled job acts as the bank rather than as a person.
- **The edge decides the address it records.** The gateway takes the caller's address from the connection, believes a forwarding header only when the peer is a trusted proxy on the private network, and then removes every forwarding header and writes one `X-Client-IP` of its own. The user service records that, and only if it is a plain IP literal; `X-Forwarded-For` is never read, because its first entry is whatever the caller typed. nginx replaces the forwarding headers for the same reason instead of appending to them.
- **The gateway routes by its own table, not by the registry.** A route names the service it calls, so an instance that registers under `account-service` receives nothing from the gateway. Service-to-service calls still resolve through Eureka (see the limitations).
- **The API documentation and the metrics scrape are closed at the edge.** Both answer 404 through the gateway unless a local run switches them on, and the switches are documented in [Developer endpoints](#developer-endpoints).
- **Refresh tokens are stored hashed.** Thirty-two random bytes, SHA-256 hashed at rest, rotated on every use, with the replacement id recorded. Reusing a rotated token revokes every session on that account in its own transaction, so the revocation survives the rejection.
- **Card PINs are hashed, never stored or returned.** A salted PBKDF2 hash with 120,000 iterations, compared in constant time. Three wrong attempts lock the PIN for fifteen minutes, and the counter commits in its own transaction so a refused request still counts.
- **An account's email address is confirmed before it holds a session.** Registering creates the account unconfirmed and issues nothing; the only path to a session is the six-digit code from the email. Codes are kept as an HMAC-SHA256 hash with a ten-minute life and are never logged, five wrong guesses retire one, guesses are counted per account and per IP address, and the hash key is a secret of its own so rotating it invalidates codes and nothing else.
- **Transfer codes are hashed per challenge.** A random salt per challenge and a SHA-256 of the code, so reading the table hands nobody a working code. One use, ten minutes, five attempts.
- **Card payments are decided by the server.** `AuthorisationPolicy` reads the stored card and answers status, expiry, international use, per-payment limit, period limit, in that order, before any money moves. Hiding a control on the screen stops nothing.
- **Roles are checked where the data is.** Admin-only operations (listing all accounts, cross-account transaction search, loan approval, cheque book and detail-change decisions, the full audit log) check `ADMIN` inside the service that owns the row.
- **A customer record is read as the bank when the bank needs it.** The payer checking a payee and the receiver's name on a transfer are reads the person asking is not entitled to, so they go to `GET /customers/internal/{id}`, which needs the internal secret rather than a customer token.
- **An account number is not a way to list the bank.** Numbers are drawn at random, so they cannot be walked from a starting point, and the lookup that answers whether a number exists is signed in, rate limited per caller (`banking.account-lookup.max-per-minute`, twenty a minute by default) and masked: the holder's name with the middle hidden and the last four digits. Only a caller holding the internal secret gets the account itself, and the gateway strips that header from anything arriving from outside.
- **No secrets in responses.** Card numbers are masked, the CVV is not stored, the PIN is never returned, refresh tokens are never returned in a list, and passwords are BCrypt hashes.
- **The signing secret is not in the repository, and a weak one is refused.** Compose generates it on first start and keeps it in a volume. A supplied value shorter than 32 characters, or one this repository publishes, stops the stack rather than quietly signing tokens with a secret everybody can read. Each service reads the secret from the environment or from the file compose generated, and refuses to start without one.
- **Every failure is one class.** Each failure a person can cause is an `ApiFailure` subclass carrying its status and code; one advice per service turns those, validation errors and unexpected exceptions into the envelope. An unexpected exception answers `INTERNAL_ERROR` with nothing internal in the body.

## Known limitations

- **The statement PDF is rendered by the transaction service, not by a report engine.** It is built with OpenPDF, and the Arabic is shaped and bidi-ordered by the service's own class over ICU4J. That covers the statement's layout; a report with charts or arbitrary scripts would want a different tool.
- **Transfer ceilings are the customer's own and nothing else.** A customer who has set none has none, and the screen says so instead of showing a figure. A real bank would also have a policy ceiling that applies before the customer sets one, and an operator console to lower it; inventing that number here would look like a policy decision nobody made.
- **Card numbers use a reserved demo prefix (`09`).** They are Luhn-valid but cannot belong to a real card, and the app labels them as demo cards.
- **Card payments are simulated through a labelled demo panel.** No card network is contacted. A customer never authorises their own payment in real life; the panel exists so the international-use and limit rules can be seen refusing and approving real server responses. Currency rates for it are fixed demo values in configuration, not a market feed.
- **Bill payment is a fixed catalogue, not a payment network.** Money moves between rows in this database; no biller is contacted.
- **A customer cannot open an account; the bank opens it.** The customer submits an application with a full name, national ID, date of birth, address and contact, and the national ID's encoded date has to agree with the date of birth given. The application waits as `SUBMITTED`, an operator starts the review (`IN_REVIEW`), and only an approval creates the account and its number. A rejection carries a written reason the customer reads. The only creation path in the account service refuses anything that is not an approved application, so registration, a direct call and a retry all fail closed, and every state change is an audit row with the operator and the reason.
- **Standing orders run hourly and scheduled transfers run once a minute**, so neither executes at a chosen second.
- **Every service still listens on its own port inside the compose network.** Nothing outside can reach those ports, but anything already inside the network can, so the trust boundary is the compose network rather than the gateway alone.
- **Eureka itself is unauthenticated.** The gateway no longer routes by what the registry says, so a rogue registration cannot take a customer's traffic; but the services still resolve each other through Eureka, and 8761 is published on the loopback interface. Requiring a credential there means passing `EUREKA_USERNAME` and `EUREKA_PASSWORD` to the registry and to every client in the compose file, which is a change to that file rather than to the services.
- **The browser journey runs in Chromium only**, at 1280, 768 and 375 pixels wide.

## Metrics and tracing

Every service answers `/actuator/prometheus` on its own port inside the compose network, and the gateway answers 404 for the same path from outside: a scrape is machine traffic, and nothing about it belongs on the public edge. Only the gateway, the front end, MailHog, Eureka and the config server publish a port, and all but the gateway are on the loopback interface.

```bash
docker compose exec -T account bash -c \
  'exec 3<>/dev/tcp/localhost/8082 && printf "GET /actuator/prometheus HTTP/1.0\r\n\r\n" >&3 && cat <&3' \
  | grep '^http_server_requests'
```

What is there: request rate and latency per endpoint, errors by status, `bank_api_failures_total` keyed by the failure code, HikariCP pool saturation, and the JVM basics. Logback event counters, HTTP sessions, class counts and file descriptor counts are switched off as noise.

Every log line carries the service name, trace id and span id. The browser starts the trace, so a failed call shows the trace id under the error message in the UI, and `docker compose logs | grep <trace-id>` follows it across every service the request touched.

Zipkin is behind an opt-in compose profile and does not start by default:

```bash
bash scripts/check-env.sh && TRACING_EXPORT=true docker compose --profile tracing up -d
# then open http://localhost:9411
```

With export off, services still trace and still write trace ids to their logs; only the export is off.

## Developer endpoints

Two endpoints describe the inside of the bank: the generated API documentation (`/v3/api-docs`, `/swagger-ui/**`) and the metrics scrape (`/actuator/prometheus`). Through the gateway both answer **404** unless a local run switches them on, and each has its own switch:

| Variable | Default | What it opens at the gateway |
|---|---|---|
| `BANKING_DOCS_ENABLED` | `false` | `/…/v3/api-docs`, `/…/swagger-ui/**`, `/…/swagger-ui.html` |
| `BANKING_METRICS_ENABLED` | `false` | `/…/actuator/prometheus` and the gateway's own `/actuator/prometheus` |

To reach Swagger while working locally, start the gateway with the documentation switched on:

```bash
bash scripts/check-env.sh && docker compose -f docker-compose.yml -f docker-compose.developer.yml up -d api-gateway
```

That override file adds the two variables to the gateway and changes nothing else. A browser can then open the gateway path, for example `http://localhost:8888/account-service/swagger-ui/index.html`. Without it the answer is 404: the services publish no port of their own, so the gateway is the only way in and it is shut.

A deployment that anyone can reach leaves both switched off. The front-end nginx and the gateway both replace the forwarding headers rather than appending to them, so the address a request is recorded with is the one the gateway decided from the connection, never one the caller wrote.

## Tests

```bash
./mvnw clean verify        # 355 tests in 59 classes
cd frontend && npm ci && npx ng build
cd frontend && npx playwright test    # against a running stack
```

The Java tests cover the card number generator (Luhn, uniqueness, expiry, the reserved prefix), the PIN hash, the authorisation policy and its decline codes, the authorisation ledger, the annuity calculator, the loan product rules (the bank's rate, and which product covers which amount and term), the loan status policy (overdue, back to active, paid off), a paid installment reading as paid, the atomic debit and credit repository methods with a 32-thread race that proves concurrent debits never drive a balance negative (Testcontainers, runs where Docker is available), the gateway's token filter and its public-path rules, the filter that keeps Swagger and the metrics scrape off the edge, the filter that decides the caller's address, the audit record's address parsing, the internal-call filter, TOTP against the RFC 6238 vector, the authenticator key's encryption and the password gate on 2FA changes, JWT claim round-tripping, customer access rules, request references and the support ticket service, the statement PDF (its endpoint, its layout, and the Arabic shaping that keeps the letters joined and the lines right to left), the admin endpoints refusing a customer's token in every service that has them, sign-in throttling, and the device session and sign-in history rules.

The Playwright journey drives the running stack in Chromium: register, read the code out of the mailbox and confirm the address, open accounts, deposit, transfer with a confirmation code read out of the email, transfer ceilings, scheduled transfer, statement and CSV, card issue, card controls, a refused and an approved card payment, loan application at the bank's own rate, admin approval with the payout landing in the account, an installment repaid from the customer's account, standing order, bill payment confirmed on screen, cheque book and support ticket requests, notifications, 2FA enrolment and login, the statement PDF download, the session list and sign-in history, the admin area's requests, customer files and audit log, dark theme, Arabic RTL, and phone viewports. A second spec walks the confirmation step on its own: that registering alone opens no session, the wrong-code message, the resend cooldown and the code it replaces, and the session the right code opens, with the code step, the wrong-code error and the session captured in both languages, both themes and at desktop and phone widths.

## Project layout

```
api-gateway/        Spring Cloud Gateway: token verification, header stripping, routing
config-server/      Spring Cloud Config Server, serves config-repo/
config-repo/        Per-service configuration
eureka-server/      Service registry
contract/           ApiResponse, ApiFailure, FieldFailure, PageResponse
security/           TokenVerifier, caller context, internal-call filter, request correlation
user/               Users, login, tokens, 2FA, password reset, audit
customer/           Customer profiles, cheque books, detail changes, support tickets
account/            Accounts, account numbers, IBANs, atomic balance changes
transaction/        Transfers, ceilings, confirmation codes, history, statements, beneficiaries, standing orders, bills
card/               Card issuing, PIN, controls, authorisation, limits, activity
loan/               Loans, calculator, repayment schedules
notification/       RabbitMQ consumer, in-app inbox, email
frontend/           Angular 18 app (English and Arabic)
db/                 Database bootstrap and the migration proof scripts
docs/               Architecture, the engineering report, screenshots
```

## Screenshots

Every image below was taken by the Playwright journey in CI against the docker compose stack, in Chromium at 1280x800 (375 px for the phone shots). The data belongs to a throwaway test user. Each customer screen is captured in English and then again after switching the app to Arabic; the admin and security screens are captured once, in English.

| English | العربية |
|---|---|
| <img src="docs/screenshots/02-dashboard.png" width="430"> | <img src="docs/screenshots/02-dashboard-ar.png" width="430"> |
| <img src="docs/screenshots/03-accounts.png" width="430"> | <img src="docs/screenshots/03-accounts-ar.png" width="430"> |
| <img src="docs/screenshots/05-transfer.png" width="430"> | <img src="docs/screenshots/05-transfer-ar.png" width="430"> |
| <img src="docs/screenshots/06c-transfer-limits.png" width="430"> | <img src="docs/screenshots/06c-transfer-limits-ar.png" width="430"> |
| <img src="docs/screenshots/07-cards-frozen.png" width="430"> | <img src="docs/screenshots/07-cards-frozen-ar.png" width="430"> |
| <img src="docs/screenshots/06b-statement.png" width="430"> | <img src="docs/screenshots/06b-statement-ar.png" width="430"> |
| <img src="docs/screenshots/08-loans.png" width="430"> | <img src="docs/screenshots/08-loans-ar.png" width="430"> |
| <img src="docs/screenshots/07d-requests.png" width="430"> | <img src="docs/screenshots/07d-requests-ar.png" width="430"> |
| <img src="docs/screenshots/09-notifications.png" width="430"> | <img src="docs/screenshots/09-notifications-ar.png" width="430"> |
| <img src="docs/screenshots/13-2fa-setup.png" width="430"> | <img src="docs/screenshots/13-2fa-setup-ar.png" width="430"> |

Rows, in order: dashboard, accounts, transfer, transfer ceilings, cards, statement, loans, service requests, notifications, settings with two-factor enrolment.

The admin area, which has its own frame and its own backend:

<p>
  <img src="docs/screenshots/adm-01-overview.png" alt="Admin overview" width="430">
  <img src="docs/screenshots/adm-02-requests-approved.png" alt="An account-opening request approved" width="430">
</p>
<p>
  <img src="docs/screenshots/adm-03-customer-file.png" alt="A customer file" width="430">
  <img src="docs/screenshots/adm-05-audit.png" alt="The audit log across services" width="430">
</p>

Sessions and sign-in history, on the customer's own settings page:

<p>
  <img src="docs/screenshots/sec-01-devices.png" alt="The devices a customer is signed in on" width="430">
  <img src="docs/screenshots/sec-02-signin-history.png" alt="Sign-in history with device and address" width="430">
</p>

The phone layout at 375 px:

<p>
  <img src="docs/screenshots/24-mobile-dashboard.png" alt="Dashboard on a 375px phone" width="210">
  <img src="docs/screenshots/22-mobile-nav-open.png" alt="Navigation drawer on a phone" width="210">
</p>
