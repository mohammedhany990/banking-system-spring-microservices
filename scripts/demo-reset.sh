#!/usr/bin/env bash
#
# Puts the stack back to the demo bank and nothing else: every customer, account, card, loan,
# transaction, notification and audit line the journeys and proofs wrote is taken out, then
# scripts/demo-seed.sh builds the seven customers a recruiter should see.
#
# Usage: bash scripts/demo-reset.sh    (needs the stack up and ADMIN_PASSWORD set)

set -euo pipefail
trap 'echo "FAILED at line $LINENO: $BASH_COMMAND"' ERR

say() { printf '%s\n' "$*"; }

sql() {
    docker compose exec -T postgres psql -U "${DB_USERNAME:-banking}" -d "$1" -v ON_ERROR_STOP=1 -tAc "$2"
}

say "--- wiping the bank back to an empty counter ---"

sql transaction "truncate table transactions, ledger_postings, ledger_entries, beneficiaries,
                 bill_payments, scheduled_transfers, standing_orders, transfer_limits,
                 transfer_confirmations continue identity cascade" > /dev/null
sql card "truncate table cards, card_authorisations, card_audit_events continue identity cascade" > /dev/null
sql loan "truncate table loans, loan_repayments, loan_audit_events continue identity cascade" > /dev/null
sql notification "truncate table notifications" > /dev/null
sql bankaccount "truncate table bank_accounts, account_applications, account_audit_events continue identity cascade" > /dev/null
sql customer "truncate table customers, support_tickets, ticket_replies, cheque_book_requests,
              personal_details_changes continue identity cascade" > /dev/null
sql userdb "delete from refresh_tokens; delete from device_sessions; delete from sign_in_attempts;
            delete from audit_log; delete from users where email <> 'admin@admin.com'" > /dev/null

say "the counter is empty: the operator is the only account left"
say ""

bash scripts/demo-seed.sh
