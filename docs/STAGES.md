# Stages

What is done, what is next, and the order. Each stage lands on its own branch and has to be
green — build, frontend and the real-browser journey — before the next one starts.

## Stage 1 — Foundations (done)

- Account as one word everywhere: module, service id, Eureka name, compose service, gateway
  route, entity, table. The schema moves by migration; the physical database keeps its name
  because renaming a database is a data move on a machine we do not control.
- Flyway baselines for every service, `ddl-auto: validate`, and a proof that runs against a
  deliberately old seeded database on every build.
- Account numbers and IBANs with a real check digit, backfilled for existing accounts.
- Per-service JWT verification from the token, never from a header.
- Refresh token rotation with reuse detection.
- One error shape with a stable code the UI maps to a sentence in the reader's language.
- Naming: repositories, DTOs, one user service, payment extras split into three.
- Card numbers generated with a reserved industry identifier so the demo cannot mint a
  number that looks like a real card.
- Observability: metrics on every service, request rate, latency, error rate by code, pool
  saturation, JVM basics, one access line per request carrying the trace id, Zipkin behind an
  opt-in compose profile.

## Stage 2 — Accounts and history (in progress)

- Explicit transaction states: PENDING, COMPLETED, REJECTED, REVERSED, stored under those
  names, with a reversible migration and a proof that no row is lost.
- Per-account transactions filtered by period, type, amount range and a search word.
- A statement for a chosen period that paginates itself, with a running balance, the account,
  the IBAN and a page number on every page. The PDF comes from the browser's print engine,
  because server-side PDF libraries do not shape Arabic.

## Stage 2b — Money enters through the teller (done)

- No customer endpoint credits a balance. The deposit endpoint is removed rather than hidden, and
  the account service refuses a credit from a caller that is neither the bank nor an administrator.
- Every movement posts a double entry: an entry with exactly two legs of the same amount, enforced
  by a deferred constraint trigger and an append-only trigger in the database, not only in code.
- A teller deposit is an operator operation in the admin area: find the account, choose the source
  (cash at the branch, cheque, incoming transfer), the amount and the reference of the money.
- The customer reads the deposit on the statement with its source, reference and operator, and
  cannot reverse it; a reversal is its own operator operation with a reason and its own entry.
- Proven under concurrency: eighty postings across sixteen threads against real PostgreSQL, and
  sixteen concurrent postings over HTTP against the running stack.

## Stage 3 — Transfers

Own accounts, saved beneficiaries, external; editable daily and monthly limits; OTP
confirmation; scheduled transfers that actually run; history with status.

## Stage 4 — Cards

Issue, freeze, unfreeze, cancel; limits and an international-use toggle; PIN change.

## Stage 5 — Security

Password change with a confirm field, 2FA toggle, open devices and sessions with revoke,
sign-in history, security notifications on sensitive changes.

## Stage 6 — Service requests

Cheque book request, complaint or ticket with follow-up, personal details update.

## Stage 7 — In-app notification inbox

## Stage 8 — Dashboard

Real totals, spending breakdown, upcoming payments.

## Stage 9 — Admin

A separate area with its own navigation, and a customer never sees the entry point. Hiding it
is cosmetic; the server check is the real one, and both have to exist.

- Review pending account-opening requests, approve or reject with a recorded reason.
- Freeze, suspend and reactivate a customer account.
- Review loan applications.
- Search for a customer and open their file: accounts, cards, loans, recent activity.
- The system-wide audit log, filterable.
- Manage users and roles.
- Summary figures: customers, pending requests, total balances.

Rules that matter more than the screens:

- Every admin endpoint checks the ADMIN role at the service, from the token. A test proves a
  customer token gets 403 on each of them.
- An admin acting on a customer's account writes an audit entry with who did it and why.
- An admin cannot read credentials, full card numbers or PINs.

Account opening is designed for this from Stage 2 onwards: an account can be created in a
pending state so that Stage 9 has something real to approve rather than a queue bolted on
afterwards.

## Debt recorded while landing stages 5 and 9

- **Account opening review is not on the normal path yet.** A customer asking for an account
  through `POST /api/v1/accounts/requests` always goes to the review queue and the account is
  unusable until someone decides. The older `POST /api/v1/accounts` path still opens an account
  immediately when `banking.account-opening.requires-review` is off, which is what the current
  browser journey uses. Before the project is finished, the customer's own open-account form
  should go through review too, and the old path should either be removed or kept only as a
  seeded-data tool. Until then the queue is real but not the only way in.
- **Card events are not in the admin audit view yet.** The admin audit screen merges the audit
  tables of the user, account and loan services. The card service has no audit table on this
  branch; when it gets one, adding it to `AuditTrail` is one client method and one source.

## Incident: a migration that only worked on an empty database

The transaction service refused to start on the first database that already held rows. Its third
migration renames `SUCCESS` to `COMPLETED` and `FAILED` to `REJECTED`; a table built by the previous
version carried a check constraint from Hibernate listing the old words, so the first row that was
renamed broke it. Flyway recorded the migration as failed, every start after that refused, and the
service crash-looped. Every screen that reads a transaction went with it, which is why the dashboard
showed two red banners and the statement page showed one before the customer touched anything.

Two things were wrong, and the second one is the one worth remembering.

The proof never could have caught it. It built the "old" schema from the baseline files, and the
baselines carry no constraints, so every migration was only ever proven against a shape no real
database has. It now adds the Hibernate-era check constraints and seeds the old vocabulary
underneath them, so the upgrade path is exercised on every build.

The repair, the first time, was to edit the migration in place. That is wrong, and I knew it was
wrong when I did it: an applied migration is immutable, because Flyway validates its checksum and a
changed one stops every database that ran it. I chose the edit because it was the smaller change and
because the only database I could see was a throwaway. It would have made every upgraded install
unbootable, which is a worse outage than the bug it repaired. The migrations were restored byte for
byte - verified by an empty diff against the commit that introduced them and by a matching sha256,
not by eye - and the repair moved to where it can actually run: a `beforeMigrate` callback in each
affected service drops the legacy constraint before any migration runs. A later migration could
never have done it, since the migration that fails runs first and stops the run.

What stops it happening again is `db/migration-checksums.sh`, which CI runs before Maven: it fails
when an already-released migration has changed, and when a migration exists that nothing has
recorded. A rule that lives only in a person's memory is the reason this happened twice in one
night.

The same class was then found in the user service: its baseline gained a column thirteen minutes
after it first landed. That one is not reverted - the earlier bytes were on main before the stack
had ever been started against these migrations, while the bytes on main now have been applied by
every install since, so reverting would break every existing database to protect a population that
could not have run it. Instead a new migration adds the column if it is missing. A database that
somehow did record the earlier bytes needs one `flyway repair`, and that case is written down here
rather than wished away.
