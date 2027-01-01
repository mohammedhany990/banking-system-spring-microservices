#!/usr/bin/env bash
#
# The same request, many times at once, on the running bank.
#
# The unit tests prove the rules against a database; this proves them through the gateway, the
# services and the network between them, which is where a retry really arrives twice. Each
# section fires the same request from eight threads and then asks the bank what happened:
# one posting, one movement of money, and a balance that never goes below zero.
#
# Usage: bash scripts/concurrency-proof.sh    (needs the stack up)

set -euo pipefail
trap 'echo "FAILED at line $LINENO: $BASH_COMMAND"' ERR

GW=${GW:-http://localhost:8888}
ADMIN_PASSWORD=${ADMIN_PASSWORD:-12345678}
PASSWORD='Passw0rd!123'
RUN=$(date +%s)
BODY=$(mktemp)
FAILURES=0
CHECKED=0

say() { printf '%s\n' "$*"; }
body() { cat "$BODY"; }

field() {
    python3 -c "
import json,sys
try:
    value = json.load(open('$BODY'))
    for step in sys.argv[1].split('.'):
        if isinstance(value, list):
            value = value[int(step)]
        elif isinstance(value, dict):
            value = value.get(step)
        else:
            value = None
        if value is None:
            break
    print('' if value is None else value)
except Exception:
    print('')
" "$1" || true
}

request() {
    local method=$1 path=$2 token=$3 payload=${4:-} key=${5:-}
    local args=(-s -o "$BODY" -w '%{http_code}' -X "$method" "$GW$path")
    [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
    [ -n "$key" ] && args+=(-H "Idempotency-Key: $key")
    if [ -n "$payload" ]; then
        args+=(-H 'Content-Type: application/json' -d "$payload")
    fi
    curl "${args[@]}"
}

sign_in() {
    local email=$1 password=$2 token=""
    for attempt in $(seq 1 12); do
        request POST /user-service/api/v1/auth/login "" "{\"email\":\"$email\",\"password\":\"$password\"}" > /dev/null
        token=$(field data.accessToken)
        if [ -n "$token" ]; then
            printf '%s' "$token"
            return 0
        fi
        sleep 3
    done
    say "FAIL could not sign in as $email: $(body)"
    return 1
}

customer_of() {
    python3 -c "
import base64, json, sys
token = sys.argv[1].split('.')[1]
token += '=' * (-len(token) % 4)
print(json.loads(base64.urlsafe_b64decode(token))['cid'])
" "$1"
}

balance_of() {
    request GET "/account-service/api/v1/accounts/$2" "$1" > /dev/null
    field data.balance
}

limits() {
    request PUT /transaction-service/api/v1/transfer-limits "$1" \
        '{"dailyLimit":100000,"monthlyLimit":100000,"confirmTransfers":false}' > /dev/null
    [ "$(field success)" = "True" ] || { say "FAIL the proof could not set the customer's own ceilings: $(body)"; exit 1; }
}

codes_of() {
    cut -d: -f2 "$1/codes" | sort | uniq -c | awk '{printf "%s x%s  ", $2, $1}'
}

account_id_of() {
    request GET "/account-service/api/v1/accounts/customer/$2" "$1" > /dev/null
    field data.0.id
}

account_number_of() {
    request GET "/account-service/api/v1/accounts/$2" "$1" > /dev/null
    field data.accountNumber
}

fund() {
    request POST /admin-service/api/v1/admin/teller/deposits "$ADMIN" \
        "{\"accountId\":$1,\"amount\":$2,\"source\":\"CASH\",\"reference\":\"CONC-$3\",\"narration\":\"Concurrency proof\"}" \
        "fund-$3" > /dev/null
    [ -n "$(field data.entryNumber)" ] || { say "FAIL the funding deposit was refused: $(body)"; exit 1; }
}

check() {
    local label=$1 expected=$2 actual=$3
    CHECKED=$((CHECKED + 1))
    if [ "$expected" = "$actual" ]; then
        printf '%-62s ok   %s\n' "$label" "$actual"
    else
        printf '%-62s FAIL expected %s, got %s\n' "$label" "$expected" "$actual"
        FAILURES=$((FAILURES + 1))
    fi
}

fire() {
    local count=$1 method=$2 path=$3 token=$4 payload=$5 key=$6
    local directory
    directory=$(mktemp -d)
    seq 1 "$count" | xargs -P "$count" -I{} sh -c "
        code=\$(curl -s -o '$directory/{}.json' -w '%{http_code}' -X '$method' '$GW$path' \
            -H 'Authorization: Bearer $token' -H 'Content-Type: application/json' \
            -H 'Idempotency-Key: $key' -d '$payload')
        echo \"{}:\$code\" >> '$directory/codes'
    "
    printf '%s' "$directory"
}

answers() {
    local directory=$1 code=$2
    grep -c ":$code\$" "$directory/codes" 2>/dev/null || true
}

say "--- the two customers this proof moves money between ---"
A=$(sign_in ci@example.com "$PASSWORD")
B=$(sign_in cipayee@example.com "$PASSWORD")
ADMIN=$(sign_in admin@admin.com "$ADMIN_PASSWORD")
CID_A=$(customer_of "$A")
CID_B=$(customer_of "$B")
ACCOUNT_A=$(account_id_of "$A" "$CID_A")
ACCOUNT_B=$(account_id_of "$B" "$CID_B")
[ -n "$ACCOUNT_A" ] && [ -n "$ACCOUNT_B" ] || { say "FAIL the two accounts are not both here"; exit 1; }
NUMBER_B=$(account_number_of "$B" "$ACCOUNT_B")
say "customer A account $ACCOUNT_A, customer B account $ACCOUNT_B ($NUMBER_B)"
limits "$A"
limits "$B"

say ""
say "--- one withdrawal, sent eight times at once ---"
fund "$ACCOUNT_A" 1000 "headroom-$RUN"
before=$(balance_of "$A" "$ACCOUNT_A")
directory=$(fire 8 POST /admin-service/api/v1/admin/teller/withdrawals "$ADMIN" \
    "{\"accountId\":$ACCOUNT_A,\"amount\":25,\"reference\":\"CONC-WD-$RUN\"}" "conc-withdraw-$RUN")
after=$(balance_of "$A" "$ACCOUNT_A")
accepted=$(answers "$directory" 200)
say "codes: $(codes_of "$directory")"
check "eight copies of one withdrawal are all answered" "8" "$accepted"
check "the account was debited once, not eight times" "25.00" \
    "$(python3 -c "print(f'{float('$before') - float('$after'):.2f}')")"
request GET "/transaction-service/api/v1/transactions/account/$ACCOUNT_A?size=20" "$A" > /dev/null
say "withdrawal rows of 25 the bank now holds: $(python3 -c "
import json
data = json.load(open('$BODY')).get('data') or {}
rows = [row for row in (data.get('content') or [])
        if row.get('transactionType') == 'WITHDRAWAL' and abs(float(row.get('amount') or 0) - 25) < 0.001]
print(len(rows), [row.get('transactionStatus') for row in rows])
")"

say ""
say "--- one transfer, sent eight times at once ---"
before=$(balance_of "$B" "$ACCOUNT_B")
directory=$(fire 8 POST /transaction-service/api/v1/transactions/transfer-to-account "$A" \
    "{\"fromAccountId\":$ACCOUNT_A,\"toAccountNumber\":\"$NUMBER_B\",\"amount\":30}" "conc-transfer-$RUN")
after=$(balance_of "$B" "$ACCOUNT_B")
accepted=$(answers "$directory" 200)
say "codes: $(codes_of "$directory")"
check "eight copies of one transfer are all answered" "8" "$accepted"
check "the payee was credited once, not eight times" "30.00" \
    "$(python3 -c "print(f'{float('$after') - float('$before'):.2f}')")"

say ""
say "--- one bill payment, sent eight times at once ---"
before=$(balance_of "$A" "$ACCOUNT_A")
directory=$(fire 8 POST /transaction-service/api/v1/bill-payments "$A" \
    "{\"accountId\":$ACCOUNT_A,\"billerCode\":\"ELEC\",\"billReference\":\"CONC-$RUN\",\"amount\":15}" "conc-bill-$RUN")
after=$(balance_of "$A" "$ACCOUNT_A")
accepted=$(( $(answers "$directory" 200) + $(answers "$directory" 409) ))
say "codes: $(codes_of "$directory")"
check "eight copies of one bill payment are all answered" "8" "$accepted"
request GET "/transaction-service/api/v1/transactions/account/$ACCOUNT_A?size=20" "$A" > /dev/null
bill_rows=$(python3 -c "
import json
data = json.load(open('$BODY')).get('data') or {}
rows = [row for row in (data.get('content') or [])
        if row.get('transactionType') == 'BILL_PAYMENT' and abs(float(row.get('amount') or 0) - 15) < 0.001]
print(len(rows))
")
say "the account moved $(python3 -c "print(f'{float('$before') - float('$after'):.2f}')") while the bill burst ran"
check "the bank holds one bill row for the burst" "1" "$bill_rows"

say ""
say "--- twenty withdrawals of ten from a balance of a hundred, all different requests ---"
held=$(balance_of "$B" "$ACCOUNT_B")
fund "$ACCOUNT_B" "$(python3 -c "print(f'{100 - float('$held'):.2f}')")" "floor-$RUN"
before=$(balance_of "$B" "$ACCOUNT_B")
say "customer B held $held, topped up to $before"
directory=$(mktemp -d)
seq 1 20 | xargs -P 20 -I{} sh -c "
    code=\$(curl -s -o '$directory/{}.json' -w '%{http_code}' -X POST \
        '$GW/admin-service/api/v1/admin/teller/withdrawals' \
        -H 'Authorization: Bearer $ADMIN' -H 'Content-Type: application/json' \
        -H 'Idempotency-Key: conc-floor-$RUN-{}' \
        -d '{\"accountId\":$ACCOUNT_B,\"amount\":10,\"reference\":\"CONC-FLOOR-$RUN-{}\"}')
    echo \"{}:\$code\" >> '$directory/codes'
"
after=$(balance_of "$B" "$ACCOUNT_B")
succeeded=$(answers "$directory" 200)
refused=$(answers "$directory" 422)
say "codes: $(codes_of "$directory")"
check "ten of the twenty were paid" "10" "$succeeded"
check "the other ten were refused for want of funds" "10" "$refused"
check "the balance stopped at zero rather than going under" "0.00" \
    "$(python3 -c "print(f'{float('$after'):.2f}')")"

say ""
say "--- one card, eight payments of thirty against a hundred a day ---"
request POST /card-service/api/v1/cards "$A" \
    "{\"accountId\":$ACCOUNT_A,\"cardType\":\"DEBIT\",\"cardNetwork\":\"VISA\"}" > /dev/null
CARD=$(field data.id)
if [ -z "$CARD" ]; then
    say "FAIL the card for the authorisation proof was not issued: $(body)"
    FAILURES=$((FAILURES + 1))
else
    request PUT "/card-service/api/v1/cards/$CARD/limits" "$A" \
        '{"perTransactionLimit":30,"periodLimit":100,"periodType":"DAILY"}' > /dev/null
    directory=$(mktemp -d)
    seq 1 8 | xargs -P 8 -I{} sh -c "
        code=\$(curl -s -o '$directory/{}.json' -w '%{http_code}' -X POST \
            '$GW/card-service/api/v1/cards/$CARD/authorisations' \
            -H 'Authorization: Bearer $A' -H 'Content-Type: application/json' \
            -d '{\"merchant\":\"Concurrency Proof {}\",\"amount\":30,\"currency\":\"EGP\"}')
        echo \"{}:\$code\" >> '$directory/codes'
    "
    approved=$(python3 - "$directory" <<'PY'
import json, pathlib, sys
total = 0
for path in pathlib.Path(sys.argv[1]).glob('*.json'):
    try:
        data = json.loads(path.read_text()).get('data') or {}
    except Exception:
        continue
    if str(data.get('outcome')) in ('APPROVED', 'approved'):
        total += 1
print(total)
PY
)
    check "no more than three payments of thirty fit under a hundred" "3" "$approved"
fi

say ""
if [ "$FAILURES" -ne 0 ]; then
    say "FAIL $FAILURES of $CHECKED concurrency checks did not hold"
    exit 1
fi
say "ok   $CHECKED concurrency checks held on the running bank"
