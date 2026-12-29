#!/usr/bin/env bash
# Builds the database the way Hibernate used to leave it, then fills it with rows that
# only make sense in the old world: hex account numbers, a loan repayment stored in the
# loans table, a beneficiary quoting an old account number. The stack then starts, Flyway
# baselines this schema at V1 and applies everything after it. migration-proof-assert.sh
# checks what came out.
set -euo pipefail

DB_USER="${DB_USERNAME:-banking}"

psql_db() {
    local database="$1"
    docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d "$database" -q
}

echo "Creating the pre-Flyway schema from each service's V1 baseline"
psql_db customer     < customer/src/main/resources/db/migration/V1__baseline.sql
psql_db bankaccount  < account/src/main/resources/db/migration/V1__baseline.sql
psql_db transaction  < transaction/src/main/resources/db/migration/V1__baseline.sql
psql_db card         < card/src/main/resources/db/migration/V1__baseline.sql
psql_db loan         < loan/src/main/resources/db/migration/V1__baseline.sql
psql_db notification < notification/src/main/resources/db/migration/V1__baseline.sql
psql_db userdb       < user/src/main/resources/db/migration/V1__baseline.sql

# Hibernate built the enum columns of the pre-Flyway tables with a check constraint naming the
# words of the day, and it is that constraint that makes a rename fail on a database that already
# has rows. A baseline cannot carry it (a fresh install never had one), so the proof puts it back
# here: without it the migrations below are only ever proven against an empty database, which is
# the one case that never happens to a person who upgrades.
echo "Adding the check constraints Hibernate wrote around the enum columns it created"
psql_db transaction <<'SQL'
alter table transactions add constraint transactions_status_check
    check (status in ('SUCCESS', 'FAILED', 'PENDING', 'REVERSED'));
SQL
psql_db loan <<'SQL'
alter table loans add constraint loans_status_check
    check (status in ('PENDING', 'APPROVED', 'REJECTED', 'PAID', 'OVERDUE'));
SQL

echo "Seeding rows that only exist in the old shape"
psql_db userdb <<'SQL'
-- A person who enrolled before the authenticator key was encrypted: the key sits in the column
-- exactly as the old code wrote it. The user service has to seal it on its next start.
-- Its id sits above the rows the rest of this script seeds, and it does not move the identity
-- sequence, so it cannot collide with the administrator seeded below or with anyone who signs up.
insert into users (id, full_name, username, email, password, role, customer_id, active,
                   totp_secret, totp_enabled) values
    (990001, 'Legacy Two Factor', 'legacytotp', 'legacytotp@example.com',
     '$2a$10$abcdefghijklmnopqrstuvABCDEFGHIJKLMNOPQRSTUVWXYZ012345', 'CUSTOMER', 999999, true,
     'JBSWY3DPEHPK3PXP', true);

insert into users (id, full_name, username, email, password, role, customer_id, active,
                   totp_secret, totp_enabled) values
    (990002, 'Legacy Spelled Role', 'legacyrole', 'legacyrole@example.com',
     '$2a$10$abcdefghijklmnopqrstuvABCDEFGHIJKLMNOPQRSTUVWXYZ012345', 'ROLE_CUSTOMER', 999998, true,
     null, false);
SQL

psql_db bankaccount <<'SQL'
insert into bank_accounts (id, customer_id, account_number, balance, account_type, active) values
    (900001, 999999, '202600000001', 1234.56, 'SAVINGS', true),
    (900002, 999999, '202648ee2486', 0.00, 'CURRENT', true);
select setval(pg_get_serial_sequence('bank_accounts', 'id'), 900002);
SQL

psql_db transaction <<'SQL'
insert into transactions (id, account_id, transaction_date, amount, type, description, status,
                          reference_number, idempotency_key) values
    (900001, 900001, now(), 100.00, 'DEPOSIT',  'Seeded completed', 'SUCCESS', 'SEED-1', 'seed-key-1'),
    (900002, 900001, now(),  25.00, 'WITHDRAWAL','Seeded failed',    'FAILED',  'SEED-2', 'seed-key-2'),
    (900003, 900001, now(),  10.00, 'DEPOSIT',  'Seeded pending',   'PENDING', 'SEED-3', 'seed-key-3'),
    (900004, 900001, now(),   5.00, 'TRANSFER', 'Seeded reversed',  'REVERSED','SEED-4', 'seed-key-4');

-- A transfer writes two rows that share a reference number: the sender's first, the receiver's
-- second. The V4 backfill has to work out which side each row is on from that alone.
insert into transactions (id, account_id, transaction_date, amount, type, description, status,
                          reference_number, related_account_id, idempotency_key) values
    (900005, 900001, now(), 40.00, 'TRANSFER', 'Seeded transfer out', 'SUCCESS', 'SEED-5', 900002, 'seed-key-5'),
    (900006, 900002, now(), 40.00, 'TRANSFER', 'Seeded transfer in',  'SUCCESS', 'SEED-5', 900001, null);
select setval(pg_get_serial_sequence('transactions', 'id'), 900006);
SQL

psql_db transaction <<'SQL'
insert into beneficiaries (id, customer_id, account_number, nickname, account_id, created_at) values
    (900001, 999999, '202600000001', 'Legacy payee', 900001, now());
select setval(pg_get_serial_sequence('beneficiaries', 'id'), 900001);
SQL

psql_db loan <<'SQL'
insert into loans (id, customer_id, bank_account_id, amount, term_in_months, interest_rate, status,
                   created_at, due_date, loan_id, is_paid, payment_date, amount_paid, late_fee) values
    (900001, 999999, 900001, 1234.56, 12, 12.0, 'APPROVED', current_date, current_date + 365,
     null, null, null, null, null),
    (900002, null, null, 102.88, null, null, null, current_date, current_date + 30,
     900001, false, null, null, null);
select setval(pg_get_serial_sequence('loans', 'id'), 900002);
SQL

psql_db userdb <<'SQL'
-- The administrator an old install already has: a username login and a local-domain email.
-- The seeder must repair this row to the documented login rather than add a second administrator.
insert into users (id, full_name, username, email, password, role, customer_id, active, totp_enabled) values
    (900001, 'Old Administrator', 'admin', 'admin@banking.local',
     '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5B0U0i5xqgB5eZbXe0mYqZ9nGm3Hy', 'ADMIN', null, true, false);
select setval(pg_get_serial_sequence('users', 'id'), 900001);
SQL

echo "Pre-Flyway database seeded"
