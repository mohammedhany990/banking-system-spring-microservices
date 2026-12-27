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
expect "repayment moved to loan_repayments"  loan "select count(*) from loan_repayments where id = 900002 and loan_id = 900001" 1
expect "repayment gone from loans"           loan "select count(*) from loans where id = 900002" 0
expect "loans no longer has loan_id"         loan "select count(*) from information_schema.columns where table_name = 'loans' and column_name = 'loan_id'" 0
expect "loans no longer has is_paid"         loan "select count(*) from information_schema.columns where table_name = 'loans' and column_name = 'is_paid'" 0

expect "beneficiary unique constraint exists" transaction "select count(*) from pg_constraint where conname = 'uk_beneficiaries_customer_account'" 1
expect "seeded beneficiary survived"          transaction "select count(*) from beneficiaries where id = 900001 and account_number = '202600000001'" 1

expect "notification message is text"         notification "select count(*) from information_schema.columns where table_name = 'notifications' and column_name = 'message' and data_type = 'text'" 1

echo "Checking the transaction state rename"
expect "seeded transactions survived"         transaction "select count(*) from transactions where id between 900001 and 900004" 4
expect "a completed transaction is COMPLETED" transaction "select count(*) from transactions where id = 900001 and status = 'COMPLETED'" 1
expect "a refused transaction is REJECTED"    transaction "select count(*) from transactions where id = 900002 and status = 'REJECTED'" 1
expect "pending is unchanged"                 transaction "select count(*) from transactions where id = 900003 and status = 'PENDING'" 1
expect "reversed is unchanged"                transaction "select count(*) from transactions where id = 900004 and status = 'REVERSED'" 1
expect "no old word is left behind"           transaction "select count(*) from transactions where status in ('SUCCESS','FAILED')" 0

echo "Checking the rename can be undone"
docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d transaction -q < db/undo/V3__rename_transaction_status_values.sql
expect "undo restores the old labels"         transaction "select count(*) from transactions where id = 900001 and status = 'SUCCESS'" 1
docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d transaction -q < transaction/src/main/resources/db/migration/V3__rename_transaction_status_values.sql
expect "and applying it again is clean"       transaction "select count(*) from transactions where id = 900001 and status = 'COMPLETED'" 1
expect "still four rows, none lost"           transaction "select count(*) from transactions where id between 900001 and 900004" 4

echo "Checking the transfer limits migration"
expect "seeded deposit is money in"                  transaction "select count(*) from transactions where id = 900001 and direction = 'IN'" 1
expect "seeded withdrawal is money out"              transaction "select count(*) from transactions where id = 900002 and direction = 'OUT'" 1
expect "the sender side of a seeded transfer is OUT" transaction "select count(*) from transactions where id = 900005 and direction = 'OUT'" 1
expect "the receiver side of it is IN"               transaction "select count(*) from transactions where id = 900006 and direction = 'IN'" 1
expect "no transaction is left without a direction"  transaction "select count(*) from transactions where direction is null" 0
expect "the transfer limits table exists"            transaction "select count(*) from information_schema.tables where table_name = 'transfer_limits'" 1
expect "six seeded transactions, none lost"          transaction "select count(*) from transactions where id between 900001 and 900006" 6

echo "Checking the transfer limits migration can be undone"
docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d transaction -q < db/undo/V4__transfer_limits.sql
expect "undo removes the direction column"  transaction "select count(*) from information_schema.columns where table_name = 'transactions' and column_name = 'direction'" 0
expect "undo removes the limits table"      transaction "select count(*) from information_schema.tables where table_name = 'transfer_limits'" 0
# Undoing V4 drops a table and a column that later migrations add to, so every migration is
# replayed in order afterwards. They are all written to be safe to run again; if one ever is not,
# this line fails and says so instead of leaving the schema half a migration behind.
for migration in transaction/src/main/resources/db/migration/V*.sql; do
    docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d transaction -q < "$migration"
done
expect "and applying it again lands the same sender"     transaction "select count(*) from transactions where id = 900005 and direction = 'OUT'" 1
expect "and applying it again lands the same receiver"   transaction "select count(*) from transactions where id = 900006 and direction = 'IN'" 1
expect "and the later migrations are back"               transaction "select count(*) from information_schema.columns where table_name = 'transfer_limits' and column_name = 'confirm_transfers'" 1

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

if [ "$failures" -ne 0 ]; then
    echo "Migration proof failed with $failures problem(s)"
    exit 1
fi
echo "Migration proof passed"
