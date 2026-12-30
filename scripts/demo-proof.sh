#!/usr/bin/env bash
set -euo pipefail

GATEWAY=${GATEWAY:-http://localhost:8888}
DEMO_EMAIL=${DEMO_EMAIL:-nour.hassan@hanybank.example}
DEMO_PASSWORD=${DEMO_PASSWORD:-Demo!Pass123}
ADMIN_EMAIL=${ADMIN_EMAIL:-admin@admin.com}
ADMIN_PASSWORD=${ADMIN_PASSWORD:-12345678}
DB_USERNAME=${DB_USERNAME:-banking}

say() { printf '%s\n' "$*"; }
fail() { say "FAIL $*"; exit 1; }

sql() { docker compose exec -T postgres psql -U "$DB_USERNAME" -d "$1" -tAc "$2"; }

token_of() {
  curl -s -X POST "$GATEWAY/user-service/api/v1/auth/login" -H "Content-Type: application/json" \
    -d "{\"email\":\"$1\",\"password\":\"$2\"}" \
    | python3 -c "import sys,json; print((json.load(sys.stdin).get('data') or {}).get('accessToken') or '')"
}

customer_of() {
  python3 -c "import base64,json,sys; token=sys.argv[1].split('.')[1]; token+='='*(-len(token)%4); print(json.loads(base64.urlsafe_b64decode(token))['cid'])" "$1"
}

say "--- every service answers before anything is asserted ---"
bash scripts/wait-for-stack.sh
for service in user customer account transaction card loan notification admin; do
  healthy=0
  for attempt in $(seq 1 60); do
    if [ "$(curl -s -o /dev/null -m 3 -w "%{http_code}" "$GATEWAY/$service/actuator/health")" = "200" ]; then
      healthy=1
      break
    fi
    sleep 3
  done
  [ "$healthy" = "1" ] || fail "$service never answered its health with 200"
done
say "ok   all eight services answer their health with 200"

say "--- the demo customer signs in ---"
token=$(token_of "$DEMO_EMAIL" "$DEMO_PASSWORD")
[ -n "$token" ] || fail "the demo customer could not sign in"
customer=$(customer_of "$token")
me=$(curl -s -H "Authorization: Bearer $token" "$GATEWAY/user-service/api/v1/auth/me")
printf '%s' "$me" | grep -q "$DEMO_EMAIL" || fail "the session does not read back as the demo customer"
say "ok   signed in as customer $customer"

say "--- his accounts and his balances ---"
curl -s -H "Authorization: Bearer $token" "$GATEWAY/account-service/api/v1/accounts/customer/$customer" -o accounts.json
python3 - <<'PY'
import json
body = json.load(open('accounts.json'))
accounts = body['data']
assert len(accounts) == 2, accounts
total = sum(float(a['balance']) for a in accounts)
assert total > 50000, total
assert all(float(a['balance']) > 0 for a in accounts), accounts
types = sorted(a['accountType'] for a in accounts)
assert types == ['CURRENT', 'SAVINGS'], types
print('ok   two accounts, %s EGP across them' % format(total, ',.2f'))
PY

say "--- the statement covers months, not days ---"
main_account=$(python3 -c "import json; a=json.load(open('accounts.json'))['data']; print(min(a,key=lambda x:x['id'])['id'])")
for attempt in $(seq 1 10); do
  curl -s -H "Authorization: Bearer $token" \
    "$GATEWAY/transaction-service/api/v1/transactions/account/$main_account/statement-detail" -o statement.json
  if python3 -c "import json,sys; sys.exit(0 if 'data' in json.load(open('statement.json')) else 1)" 2>/dev/null; then
    break
  fi
  say "the statement answered without its rows (attempt $attempt); asking again"
  sleep 5
done
python3 - <<'PY'
import datetime, json
data = json.load(open('statement.json'))['data']
rows = data['rows']
assert data['totalRows'] >= 60, data['totalRows']
dates = sorted(r['date'] for r in rows)
span = datetime.date.fromisoformat(dates[-1][:10]) - datetime.date.fromisoformat(dates[0][:10])
assert span.days >= 150, span.days
net = sum(float(r['amount']) * (1 if r['direction'] == 'IN' else -1) for r in rows)
closing = float(data['openingBalance']) + net
assert abs(closing - float(data['closingBalance'])) < 0.01, (closing, data['closingBalance'])
print('ok   %d rows over %d days, opening %s closing %s' % (
    data['totalRows'], span.days, data['openingBalance'], data['closingBalance']))
PY

say "--- his card, his loan, his inbox ---"
curl -s -H "Authorization: Bearer $token" "$GATEWAY/card-service/api/v1/cards/account/$main_account" -o cards.json
python3 - <<'PY'
import json
cards = json.load(open('cards.json'))['data']
assert len(cards) == 1, cards
assert cards[0]['status'] == 'ACTIVE', cards[0]['status']
print('ok   one active card ending', cards[0]['cardNumber'][-4:])
PY
curl -s -H "Authorization: Bearer $token" "$GATEWAY/loan-service/api/v1/loans/customer/$customer" -o loans.json
loan=$(python3 -c "import json; l=json.load(open('loans.json')); assert len(l)==1, l; assert l[0]['status']=='ACTIVE', l[0]['status']; print(l[0]['id'])")
curl -s -H "Authorization: Bearer $token" "$GATEWAY/loan-service/api/v1/loans/$loan/repayment-schedule" -o schedule.json
python3 - <<'PY'
import json
rows = json.load(open('schedule.json'))
assert len(rows) == 24, len(rows)
paid = [r for r in rows if r['status'] == 'PAID']
assert len(paid) == 3, len(paid)
print('ok   a 24 month loan with', len(paid), 'installments paid')
PY
curl -s -H "Authorization: Bearer $token" "$GATEWAY/notification-service/api/v1/notifications/inbox" -o inbox.json
python3 -c "import json; n=json.load(open('inbox.json'))['data']; assert len(n)>=5, n; print('ok  ', len(n), 'notifications in the inbox')"

say "--- the operations desk has real work ---"
admin=$(token_of "$ADMIN_EMAIL" "$ADMIN_PASSWORD")
[ -n "$admin" ] || fail "the operator could not sign in"
curl -s -H "Authorization: Bearer $admin" "$GATEWAY/admin-service/api/v1/admin/summary" -o summary.json
python3 - <<'PY'
import json
data = json.load(open('summary.json'))['data']
assert data['customers'] == 9, data
assert data['totalAccounts'] == 20, data
assert data['pendingAccountRequests'] == 1, data
assert data['pendingLoans'] == 1, data
assert float(data['totalBalance']) > 2000000, data
print('ok   %s customers, %s accounts, %s EGP, %s account requests waiting, %s loan applications waiting' % (
    data['customers'], data['totalAccounts'], format(float(data['totalBalance']), ',.2f'),
    data['pendingAccountRequests'], data['pendingLoans']))
PY
curl -s -H "Authorization: Bearer $admin" "$GATEWAY/admin-service/api/v1/admin/account-applications?status=SUBMITTED" -o requests.json
python3 -c "import json; r=json.load(open('requests.json'))['data']; assert len(r)==1, r; assert r[0]['accountType']=='SAVINGS', r; print('ok   a savings account application is waiting for a decision')"
curl -s -H "Authorization: Bearer $admin" "$GATEWAY/admin-service/api/v1/admin/customers/5/file" -o file.json
python3 - <<'PY'
import json
data = json.load(open('file.json'))['data']
accounts = data['accounts']
frozen = [a for a in accounts if not a['active']]
assert frozen, accounts
print('ok   customer 5 holds an account the bank froze:', frozen[0]['accountNumber'])
PY
curl -s -H "Authorization: Bearer $admin" "$GATEWAY/admin-service/api/v1/admin/audit?size=50" -o audit.json
python3 -c "import json; a=json.load(open('audit.json'))['data']; assert a['totalElements']>=20, a['totalElements']; print('ok  ', a['totalElements'], 'audit entries across the services')"

say "--- the ledger and the balances agree, and nothing from the journey is left ---"
unbalanced=$(sql transaction "select count(*) from (select entry_id from ledger_postings group by 1 having count(*) <> 2 or sum(case when side='DEBIT' then amount else 0 end) <> sum(case when side='CREDIT' then amount else 0 end)) x")
[ "$unbalanced" = "0" ] || fail "$unbalanced ledger entries do not balance"
customers=$(sql customer "select count(*) from customers")
[ "$customers" = "9" ] || fail "$customers customers are in the database, not 9"
residue=$(sql userdb "select count(*) from users where email like '%@example.com'")
[ "$residue" = "0" ] || fail "$residue accounts from the journey are still there"
ledger_total=$(sql transaction "select coalesce(sum(case when side='CREDIT' then amount else -amount end),0) from ledger_postings where account_kind='CUSTOMER'")
balance_total=$(sql bankaccount "select coalesce(sum(balance),0) from accounts")
python3 -c "import sys; assert abs(float(sys.argv[1]) - float(sys.argv[2])) < 0.01, sys.argv[1:]; print('ok   the ledger says', format(float(sys.argv[1]), ',.2f'), 'and the accounts say', format(float(sys.argv[2]), ',.2f'))" "$ledger_total" "$balance_total"
say "the demo dataset is what the stack is showing"
