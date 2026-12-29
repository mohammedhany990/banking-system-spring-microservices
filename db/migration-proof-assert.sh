#!/usr/bin/env bash
# Runs after the stack is up. Asserts that Flyway adopted the pre-existing database, that
# every migration did what it claims, and that no seeded row was lost or rewritten.
set -euo pipefail

DB_USER="${DB_USERNAME:-banking}"
failures=0

query() {
    docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d "$1" -tAc "$2" | tr -d '[:space:]'
}

echo "Waiting for the account backfill to finish"
for _ in $(seq 1 60); do
    if [ "$(query bankaccount 'select count(*) from accounts where iban is null')" = "0" ]; then
        break
    fi
    sleep 2
done

expect() {
    local label="$1" database="$2" sql="$3" wanted="$4"
    local actual
    actual="$(query "$database" "$sql")"
    if [ "$actual" = "$wanted" ]; then
        echo "ok   $label"
    else
        echo "FAIL $label: wanted [$wanted], got [$actual]"
        failures=$((failures + 1))
    fi
}

expect "seeded accounts survived"            bankaccount "select count(*) from accounts where id in (900001, 900002)" 2
expect "every account number is 17 digits"   bankaccount "select count(*) from accounts where account_number !~ '^[0-9]{17}\$'" 0
expect "every account has an EG IBAN"        bankaccount "select count(*) from accounts where iban is null or iban !~ '^EG[0-9]{27}\$'" 0
expect "existing accounts are OPEN, not under review" bankaccount "select count(*) from accounts where id in (900001, 900002) and opening_status = 'OPEN'" 2
expect "old numbers kept as legacy"          bankaccount "select count(*) from accounts where legacy_account_number in ('202600000001','202648ee2486')" 2
expect "balances untouched"                  bankaccount "select count(*) from accounts where id = 900001 and balance = 1234.56" 1

expect "seeded loan survived"                loan "select count(*) from loans where id = 900001 and amount = 1234.56" 1
expect "the payout migration created the loan products" loan "select count(*) from information_schema.tables where table_name = 'loan_products'" 1
expect "repayment moved to loan_repayments"  loan "select count(*) from loan_repayments where id = 900002 and loan_id = 900001" 1
expect "repayment gone from loans"           loan "select count(*) from loans where id = 900002" 0
expect "loans no longer has loan_id"         loan "select count(*) from information_schema.columns where table_name = 'loans' and column_name = 'loan_id'" 0
expect "loans no longer has is_paid"         loan "select count(*) from information_schema.columns where table_name = 'loans' and column_name = 'is_paid'" 0

expect "beneficiary unique constraint exists" transaction "select count(*) from pg_constraint where conname = 'uk_beneficiaries_customer_account'" 1
expect "seeded beneficiary survived"          transaction "select count(*) from beneficiaries where id = 900001 and account_number = '202600000001'" 1

expect "every customer has a language the bank writes in" customer \
    "select count(*) from information_schema.columns where table_name = 'customers' and column_name = 'preferred_language' and is_nullable = 'NO'" 1

expect "notification message is text"         notification "select count(*) from information_schema.columns where table_name = 'notifications' and column_name = 'message' and data_type = 'text'" 1

expect "request keys are scoped to a customer"      transaction "select count(*) from pg_constraint where conname = 'uk_transactions_customer_idempotency'" 1
expect "no bank-wide transaction key constraint"    transaction "select count(*) from pg_constraint where conname = 'transactions_idempotency_key_key'" 0
expect "bill request keys are scoped to a customer" transaction "select count(*) from pg_constraint where conname = 'uk_bill_payments_customer_idempotency'" 1
expect "no bank-wide bill key constraint"           transaction "select count(*) from pg_constraint where conname = 'bill_payments_idempotency_key_key'" 0
expect "seeded transactions carry no customer"      transaction "select count(*) from transactions where id between 900001 and 900006 and customer_id is null" 6

echo "Checking the authenticator key that was stored in plaintext"
for _ in $(seq 1 60); do
    if [ "$(query userdb "select count(*) from users where username = 'legacytotp' and totp_secret like 'v1:%'")" = "1" ]; then
        break
    fi
    sleep 2
done
expect "the seeded plaintext key was sealed on boot" userdb "select count(*) from users where username = 'legacytotp' and totp_secret like 'v1:%'" 1
expect "no authenticator key is left in plaintext"   userdb "select count(*) from users where totp_secret is not null and totp_secret not like 'v1:%'" 0
expect "the seeded account kept two-step sign-in on"  userdb "select count(*) from users where username = 'legacytotp' and totp_enabled" 1

echo "Checking the transaction state rename"
expect "seeded transactions survived"         transaction "select count(*) from transactions where id between 900001 and 900004" 4
expect "a completed transaction is COMPLETED" transaction "select count(*) from transactions where id = 900001 and status = 'COMPLETED'" 1
expect "a refused transaction is REJECTED"    transaction "select count(*) from transactions where id = 900002 and status = 'REJECTED'" 1
expect "pending is unchanged"                 transaction "select count(*) from transactions where id = 900003 and status = 'PENDING'" 1
expect "reversed is unchanged"                transaction "select count(*) from transactions where id = 900004 and status = 'REVERSED'" 1
expect "no old word is left behind"           transaction "select count(*) from transactions where status in ('SUCCESS','FAILED')" 0
expect "the legacy status constraint is gone" transaction "select count(*) from pg_constraint where conname = 'transactions_status_check'" 0
expect "a loan approved before payout is closed" loan "select count(*) from loans where id = 900001 and status = 'CANCELLED'" 1
expect "the legacy loan constraint is gone"   loan "select count(*) from pg_constraint where conname = 'loans_status_check'" 0

echo "Checking the undo scripts on a copy of the database"
# An undo proof has to change a schema to show the undo works, and doing that to the database the
# stack is running on leaves it behind Flyway's history. So the proof works on a copy: dump the
# migrated database into a scratch one, undo and re-apply there, then throw the copy away. The
# live database is never touched, which is why there is nothing to repair afterwards.
docker compose exec -T postgres dropdb -U "$DB_USER" --if-exists undo_proof
docker compose exec -T postgres createdb -U "$DB_USER" undo_proof
docker compose exec -T postgres pg_dump -U "$DB_USER" -d transaction --no-owner --no-privileges \
    | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d undo_proof -q

expect "the copy carries the migrated data"   undo_proof "select count(*) from transactions where id = 900001 and status = 'COMPLETED'" 1

docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d undo_proof -q < db/undo/V3__rename_transaction_status_values.sql
expect "the rename undo restores the old labels"  undo_proof "select count(*) from transactions where id = 900001 and status = 'SUCCESS'" 1
docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d undo_proof -q < transaction/src/main/resources/db/migration/V3__rename_transaction_status_values.sql
expect "and applying it again is clean"           undo_proof "select count(*) from transactions where id = 900001 and status = 'COMPLETED'" 1

docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d undo_proof -q < db/undo/V4__transfer_limits.sql
expect "the limits undo removes the direction column" undo_proof "select count(*) from information_schema.columns where table_name = 'transactions' and column_name = 'direction'" 0
expect "the limits undo removes the limits table"     undo_proof "select count(*) from information_schema.tables where table_name = 'transfer_limits'" 0
docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d undo_proof -q < transaction/src/main/resources/db/migration/V4__transfer_limits.sql
expect "and applying it again lands the same sender"   undo_proof "select count(*) from transactions where id = 900005 and direction = 'OUT'" 1
expect "and applying it again lands the same receiver" undo_proof "select count(*) from transactions where id = 900006 and direction = 'IN'" 1

docker compose exec -T postgres dropdb -U "$DB_USER" undo_proof
expect "the live database is untouched"       transaction "select count(*) from transactions where id = 900001 and status = 'COMPLETED'" 1
expect "and the later columns are still there" transaction "select count(*) from information_schema.columns where table_name = 'transfer_limits' and column_name = 'confirm_transfers'" 1

echo "Checking every IBAN check digit"
ibans="$(docker compose exec -T postgres psql -U "$DB_USER" -d bankaccount -tAc "select iban from accounts")"
if ! python3 - "$ibans" <<'PY'
import sys
raw = sys.argv[1].split()
bad = []
for iban in raw:
    rearranged = iban[4:] + iban[:4]
    digits = ''.join(str(int(c, 36)) for c in rearranged)
    if int(digits) % 97 != 1:
        bad.append(iban)
if not raw:
    print("FAIL no IBANs to check")
    sys.exit(1)
if bad:
    print("FAIL invalid IBAN check digits: " + ", ".join(bad))
    sys.exit(1)
print(f"ok   {len(raw)} IBANs pass the mod-97 check")
PY
then
    failures=$((failures + 1))
fi

expect "the old administrator row was repaired to the documented login" userdb \
    "select count(*) from users where role = 'ADMIN' and username = 'admin@admin.com' and email = 'admin@admin.com'" "1"
expect "no second administrator appeared" userdb \
    "select count(*) from users where role = 'ADMIN'" "1"
expect "no administrator still logs in with the old username" userdb \
    "select count(*) from users where username = 'admin' or email = 'admin@banking.local'" "0"
expect "every existing person is still a customer" userdb \
    "select count(*) from users where id in (990001, 990002) and role = 'CUSTOMER'" "2"
expect "an old spelling of the role was read as a customer" userdb \
    "select count(*) from users where username = 'legacyrole' and role = 'CUSTOMER'" "1"
expect "nobody but the administrator is an operator" userdb \
    "select count(*) from users where role not in ('ADMIN', 'CUSTOMER')" "0"

if [ "$failures" -ne 0 ]; then
    echo "Migration proof failed with $failures problem(s)"
    exit 1
fi
echo "Migration proof passed"
