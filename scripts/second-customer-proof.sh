#!/usr/bin/env bash
#
# One customer against another.
#
# The bank's rule is that a customer sees their own money and their own records, and nobody
# else's. Reading the code says that is enforced; this says it on the running stack. Two
# customers are registered and funded, the second one is given every kind of record the bank
# keeps, and then every customer endpoint that takes an id in the path or in the body is called
# with the *other* customer's token and the first customer's ids.
#
# A refusal is 403 (or 404 where the endpoint deliberately hides that it exists). A 2xx is a
# finding: the endpoint answered to the wrong customer. The second customer's balance is read
# before and after, because a status code is not the whole answer.
#
# Usage: bash scripts/second-customer-proof.sh    (needs the stack up, ADMIN_PASSWORD set)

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
    local method=$1 path=$2 token=$3 payload=${4:-}
    local args=(-s -o "$BODY" -w '%{http_code}' -X "$method" "$GW$path")
    [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
    if [ -n "$payload" ]; then
        args+=(-H 'Content-Type: application/json' -d "$payload")
    fi
    curl "${args[@]}"
}

probe() {
    local label=$1 method=$2 path=$3 payload=${4:-}
    local code
    code=$(request "$method" "$path" "$A" "$payload")
    CHECKED=$((CHECKED + 1))
    printf '%-58s -> %s\n' "$label" "$code"
    case "$code" in
        2*)
            say "FAIL $label answered $code for the wrong customer: $(body)"
            FAILURES=$((FAILURES + 1))
            ;;
        400|403|409|422)
            ;;
        404|405)
            say "FAIL $label answered $code: there is no such endpoint, so the check proved nothing"
            FAILURES=$((FAILURES + 1))
            ;;
        *)
            say "FAIL $label answered $code instead of refusing: $(body)"
            FAILURES=$((FAILURES + 1))
            ;;
    esac
}

register() {
    local email=$1 name=$2 username=$3 code
    code=$(request POST /user-service/api/v1/auth/register "" \
        "{\"fullName\":\"$name\",\"username\":\"$username\",\"email\":\"$email\",\"password\":\"$PASSWORD\"}")
    say "register $email -> $code $(body)"
    case "$code" in
        200|201) ;;
        *) say "FAIL the second customer could not register"; exit 1 ;;
    esac
    bash scripts/verify-email.sh "$email" > /dev/null \
        || { say "FAIL the confirmation code for $email never arrived"; exit 1; }
    say "confirmed $email"
}

sign_in() {
    local email=$1 password=$2 token=""
    for attempt in $(seq 1 12); do
        request POST /user-service/api/v1/auth/login "" \
            "{\"email\":\"$email\",\"password\":\"$password\"}" > /dev/null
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

open_account() {
    local token=$1 national_id=$2
    local application number=""
    for attempt in $(seq 1 24); do
        request POST /account-service/api/v1/accounts/applications "$token" \
            "{\"fullName\":\"Second Customer\",\"nationalId\":\"$national_id\",\"dateOfBirth\":\"1990-01-04\",\"address\":\"1 Proof Street\",\"city\":\"Cairo\",\"contactPhone\":\"01000000000\",\"accountType\":\"CURRENT\"}" > /dev/null
        application=$(field data.id)
        if [ -n "$application" ]; then
            request POST "/account-service/api/v1/admin/accounts/applications/$application/decision" "$ADMIN" \
                '{"approved":true,"reason":"Second-customer proof"}' > /dev/null
            number=$(field data.accountNumber)
            if [ -n "$number" ]; then
                printf '%s' "$number"
                return 0
            fi
        fi
        sleep 5
    done
    say "FAIL could not open an account for national ID $national_id: $(body)"
    return 1
}

open_current_account() {
    local token=$1 national_id=$2 application number=""
    for attempt in $(seq 1 12); do
        request POST /account-service/api/v1/accounts/applications "$token" \
            "{\"fullName\":\"Second Customer\",\"nationalId\":\"$national_id\",\"dateOfBirth\":\"1990-01-04\",\"address\":\"1 Proof Street\",\"city\":\"Cairo\",\"contactPhone\":\"01000000000\",\"accountType\":\"CURRENT\"}" > /dev/null
        application=$(field data.id)
        if [ -n "$application" ]; then
            request POST "/account-service/api/v1/admin/accounts/applications/$application/decision" "$ADMIN" \
                '{"approved":true,"reason":"Second-customer proof"}' > /dev/null
            number=$(field data.id)
            if [ -n "$number" ]; then
                printf '%s' "$number"
                return 0
            fi
        fi
        echo "the current account application for the cheque book attempt $attempt did not open yet: $(body)" >&2
        sleep 3
    done
    return 1
}

account_id_of() {
    local token=$1 customer=$2
    request GET "/account-service/api/v1/accounts/customer/$customer" "$token" > /dev/null
    field data.0.id
}

account_number_of() {
    local token=$1 customer=$2
    request GET "/account-service/api/v1/accounts/customer/$customer" "$token" > /dev/null
    field data.0.accountNumber
}

balance_of() {
    local token=$1 customer=$2
    request GET "/account-service/api/v1/accounts/customer/$customer" "$token" > /dev/null
    field data.0.balance
}

fund() {
    local account_id=$1 amount=$2 key=$3
    request POST /admin-service/api/v1/admin/teller/deposits "$ADMIN" \
        "{\"accountId\":$account_id,\"amount\":$amount,\"source\":\"CASH\",\"reference\":\"SC-$key\",\"narration\":\"Second-customer proof\"}" > /dev/null
    [ -n "$(field data.entryNumber)" ] || { say "FAIL the funding deposit was refused: $(body)"; return 1; }
}

say "--- two customers, both already in the bank ---"
A=$(sign_in ci@example.com "$PASSWORD")
B=$(sign_in cipayee@example.com "$PASSWORD")
ADMIN=$(sign_in admin@admin.com "$ADMIN_PASSWORD")
CID_A=$(customer_of "$A")
CID_B=$(customer_of "$B")
ACCOUNT_A=$(account_id_of "$A" "$CID_A")
ACCOUNT_B=$(account_id_of "$B" "$CID_B")
NUMBER_A=$(account_number_of "$A" "$CID_A")
NUMBER_B=$(account_number_of "$B" "$CID_B")
if [ -z "$ACCOUNT_A" ] || [ -z "$ACCOUNT_B" ] || [ -z "$NUMBER_A" ] || [ -z "$NUMBER_B" ]; then
    say "FAIL the two customers this sweep needs are not both here: A $ACCOUNT_A $NUMBER_A, B $ACCOUNT_B $NUMBER_B"
    exit 1
fi
say "customer A: customer $CID_A account $NUMBER_A (#$ACCOUNT_A)"
say "customer B: customer $CID_B account $NUMBER_B (#$ACCOUNT_B)"

say ""
say "--- the second customer is given one of everything the bank keeps ---"
request POST /card-service/api/v1/cards "$B" \
    "{\"accountId\":$ACCOUNT_B,\"cardType\":\"DEBIT\",\"cardNetwork\":\"VISA\"}" > /dev/null
CARD_B=$(field data.id)
request POST /transaction-service/api/v1/beneficiaries "$B" \
    "{\"accountNumber\":\"$NUMBER_A\",\"nickname\":\"Second A\"}" > /dev/null
BENEFICIARY_B=$(field data.id)
request POST /customer-service/api/v1/tickets "$B" \
    '{"subject":"A card that will not tap","description":"The card is refused at the gate.","category":"CARD"}' > /dev/null
TICKET_B=$(field data.id)
CHEQUE_B=""
CHEQUE_ACCOUNT=$(open_current_account "$B" "2900104$(printf "%07d" $((RUN % 10000000)))" 2>/dev/null || true)
if [ -n "$CHEQUE_ACCOUNT" ]; then
    request POST /customer-service/api/v1/cheque-book-requests "$B" \
        "{\"accountId\":$CHEQUE_ACCOUNT,\"leaves\":25}" > /dev/null
    CHEQUE_B=$(field data.id)
fi
request POST /customer-service/api/v1/details-changes "$B" \
    '{"phone":"01000000009"}' > /dev/null
DETAILS_B=$(field data.id)
request POST /transaction-service/api/v1/scheduled-transfers "$B" \
    "{\"fromAccountId\":$ACCOUNT_B,\"toAccountNumber\":\"$NUMBER_A\",\"amount\":10,\"description\":\"Later\",\"executeOn\":\"$(date -d '+2 days' +%Y-%m-%d)\"}" > /dev/null
SCHEDULED_B=$(field data.id)
request POST /transaction-service/api/v1/standing-orders "$B" \
    "{\"fromAccountId\":$ACCOUNT_B,\"toAccountNumber\":\"$NUMBER_A\",\"amount\":5,\"description\":\"Monthly\",\"frequency\":\"MONTHLY\",\"firstExecutionDate\":\"$(date -d '+30 days' +%Y-%m-%d)\"}" > /dev/null
ORDER_B=$(field data.id)
request POST /transaction-service/api/v1/bill-payments "$B" \
    "{\"accountId\":$ACCOUNT_B,\"billerCode\":\"ELEC\",\"billReference\":\"SC-$RUN\",\"amount\":10}" > /dev/null
BILL_B=$(field data.id)
request POST /loan-service/api/v1/loans/apply "$B" \
    "{\"customerId\":$CID_B,\"accountId\":$ACCOUNT_B,\"amount\":7500,\"termInMonths\":12}" > /dev/null
LOAN_ANSWER=$(body)
request GET "/loan-service/api/v1/loans/customer/$CID_B" "$B" > /dev/null
LOAN_B=$(field 0.id)
if [ -n "$LOAN_B" ]; then
    request PUT "/loan-service/api/v1/loans/$LOAN_B/approve" "$ADMIN" > /dev/null || true
fi
request GET /notification-service/api/v1/notifications/inbox "$B" > /dev/null
NOTIFICATION_B=$(field data.0.id)
APPLICATION_B=$(request POST /account-service/api/v1/accounts/applications "$B" \
    "{\"fullName\":\"Second B\",\"nationalId\":\"2900104$(printf "%07d" $((RUN % 10000000)))\",\"dateOfBirth\":\"1990-01-04\",\"address\":\"2 Proof Street\",\"city\":\"Cairo\",\"contactPhone\":\"01000000000\",\"accountType\":\"FIXED_DEPOSIT\"}" > /dev/null; field data.id)

for pair in "card:$CARD_B" "beneficiary:$BENEFICIARY_B" "ticket:$TICKET_B" "cheque book:$CHEQUE_B" \
    "details change:$DETAILS_B" "scheduled transfer:$SCHEDULED_B" "standing order:$ORDER_B" \
    "bill payment:$BILL_B" "loan:$LOAN_B" "notification:$NOTIFICATION_B" "application:$APPLICATION_B"; do
    name=${pair%%:*}
    id=${pair#*:}
    if [ -z "$id" ]; then
        if [ "$name" = "loan" ]; then
            say "  loan: not covered, the application was refused: $LOAN_ANSWER"
        elif [ "$name" = "cheque book" ]; then
            say "  cheque book: not covered, the second customer has no current account to order one on"
        else
            say "FAIL the second customer has no $name to defend: $(body)"
            FAILURES=$((FAILURES + 1))
        fi
    else
        say "  $name $id"
    fi
done

BALANCE_BEFORE=$(balance_of "$B" "$CID_B")

say ""
say "--- the first customer's token on the second customer's accounts ---"
probe "read the account" GET "/account-service/api/v1/accounts/$ACCOUNT_B"
probe "read the account by customer" GET "/account-service/api/v1/accounts/customer/$CID_B"
probe "read the account by number" GET "/account-service/api/v1/accounts/account-number/$NUMBER_B"
probe "debit the account" POST "/account-service/api/v1/accounts/$ACCOUNT_B/debit" '{"amount":1}'
probe "credit the account" POST "/account-service/api/v1/accounts/$ACCOUNT_B/credit" '{"amount":1}'
probe "change the account" PUT "/account-service/api/v1/accounts/$ACCOUNT_B" '{"accountType":"SAVINGS"}'
probe "deactivate the account" PATCH "/account-service/api/v1/accounts/$ACCOUNT_B/deactivate"
probe "close the account" DELETE "/account-service/api/v1/accounts/$ACCOUNT_B"
probe "open an account on the second customer's application" POST /account-service/api/v1/accounts "{\"applicationId\":$APPLICATION_B}"
probe "list every account" GET /account-service/api/v1/accounts
probe "search accounts by type" GET /account-service/api/v1/accounts/account-type/CURRENT

say ""
say "--- the second customer's money ---"
probe "read the statement" GET "/transaction-service/api/v1/transactions/account/$ACCOUNT_B"
probe "read the statement detail" GET "/transaction-service/api/v1/transactions/account/$ACCOUNT_B/statement-detail"
probe "download the statement" GET "/transaction-service/api/v1/transactions/account/$ACCOUNT_B/statement"
probe "download the statement as a PDF" GET "/transaction-service/api/v1/transactions/account/$ACCOUNT_B/statement.pdf"
probe "withdraw from the account" POST /transaction-service/api/v1/transactions/withdraw "{\"accountId\":$ACCOUNT_B,\"amount\":1}"
probe "transfer out of the account" POST /transaction-service/api/v1/transactions/transfer "{\"fromAccountId\":$ACCOUNT_B,\"toAccountId\":$ACCOUNT_A,\"amount\":1}"
probe "transfer out by number" POST /transaction-service/api/v1/transactions/transfer-to-account "{\"fromAccountId\":$ACCOUNT_B,\"toAccountNumber\":\"$NUMBER_A\",\"amount\":1}"
probe "pay a bill from the account" POST /transaction-service/api/v1/bill-payments "{\"accountId\":$ACCOUNT_B,\"billerCode\":\"ELEC\",\"billReference\":\"SC-X\",\"amount\":1}"
probe "schedule a transfer from the account" POST /transaction-service/api/v1/scheduled-transfers "{\"fromAccountId\":$ACCOUNT_B,\"toAccountNumber\":\"$NUMBER_A\",\"amount\":1,\"executeOn\":\"$(date -d '+3 days' +%Y-%m-%d)\"}"
probe "set a standing order on the account" POST /transaction-service/api/v1/standing-orders "{\"fromAccountId\":$ACCOUNT_B,\"toAccountNumber\":\"$NUMBER_A\",\"amount\":1,\"frequency\":\"MONTHLY\",\"firstExecutionDate\":\"$(date -d '+31 days' +%Y-%m-%d)\"}"
probe "cancel the second customer's scheduled transfer" DELETE "/transaction-service/api/v1/scheduled-transfers/$SCHEDULED_B"
probe "cancel the second customer's standing order" DELETE "/transaction-service/api/v1/standing-orders/$ORDER_B"
probe "delete the second customer's beneficiary" DELETE "/transaction-service/api/v1/beneficiaries/$BENEFICIARY_B"
probe "put a message in the second customer's inbox" POST /notification-service/api/v1/notifications "{\"customerId\":$CID_B,\"customerEmail\":\"second-b-$RUN@example.com\",\"title\":\"From someone else\",\"type\":\"TRANSFER\",\"message\":\"A message the bank did not send\"}"
probe "read the second customer's notifications" GET "/notification-service/api/v1/notifications/customer/$CID_B"
probe "mark the second customer's notification read" PUT "/notification-service/api/v1/notifications/$NOTIFICATION_B/read?isRead=true"

request GET /transaction-service/api/v1/beneficiaries "$A" > /dev/null
if python3 -c "
import json, sys
rows = json.load(open('$BODY')).get('data') or []
sys.exit(0 if any(str(row.get('id')) == '$BENEFICIARY_B' for row in rows) else 1)
"; then
    say "FAIL the first customer's beneficiary list carries the second customer's beneficiary $BENEFICIARY_B"
    FAILURES=$((FAILURES + 1))
else
    say "the first customer's own beneficiary list holds no row of the second customer's"
fi
CHECKED=$((CHECKED + 1))

say ""
say "--- the second customer's cards ---"
probe "read the card" GET "/card-service/api/v1/cards/$CARD_B"
probe "read the cards of the account" GET "/card-service/api/v1/cards/account/$ACCOUNT_B"
probe "freeze the card" PUT "/card-service/api/v1/cards/$CARD_B/freeze"
probe "unfreeze the card" PUT "/card-service/api/v1/cards/$CARD_B/unfreeze"
probe "block the card" PUT "/card-service/api/v1/cards/$CARD_B/block"
probe "cancel the card" PUT "/card-service/api/v1/cards/$CARD_B/cancel"
probe "replace the card" PUT "/card-service/api/v1/cards/$CARD_B/replace"
probe "turn on international use" PUT "/card-service/api/v1/cards/$CARD_B/international" '{"enabled":true}'
probe "change the card's limits" PUT "/card-service/api/v1/cards/$CARD_B/limits" '{"perTransactionLimit":5000,"periodLimit":5000,"periodType":"DAILY"}'
probe "change the card's PIN" PUT "/card-service/api/v1/cards/$CARD_B/pin" '{"newPin":"4821"}'
probe "read the card's authorisations" GET "/card-service/api/v1/cards/$CARD_B/authorisations"
probe "authorise a payment on the card" POST "/card-service/api/v1/cards/$CARD_B/authorisations" '{"merchant":"Someone Else","amount":5,"currency":"EGP"}'
probe "issue a card on the second customer's account" POST /card-service/api/v1/cards "{\"accountId\":$ACCOUNT_B,\"cardType\":\"DEBIT\",\"cardNetwork\":\"VISA\"}"

say ""
say "--- the second customer's loans ---"
probe "read the loan" GET "/loan-service/api/v1/loans/$LOAN_B"
probe "read the loans of the customer" GET "/loan-service/api/v1/loans/customer/$CID_B"
probe "read the repayment schedule" GET "/loan-service/api/v1/loans/$LOAN_B/repayment-schedule"
probe "read the repayments" GET "/loan-service/api/v1/loans/$LOAN_B/repayments"
probe "cancel the loan" PUT "/loan-service/api/v1/loans/$LOAN_B/cancel"
probe "pay an installment from the first customer's account" POST "/loan-service/api/v1/loans/$LOAN_B/repayments/1/pay" "{\"accountId\":$ACCOUNT_A}"
probe "apply for a loan in the second customer's name" POST /loan-service/api/v1/loans/apply "{\"customerId\":$CID_B,\"accountId\":$ACCOUNT_B,\"amount\":500,\"termInMonths\":6}"
probe "list every loan" GET /loan-service/api/v1/loans
probe "list the loans of a status" GET /loan-service/api/v1/loans/status/ACTIVE

say ""
say "--- the second customer's record and requests ---"
probe "read the customer record" GET "/customer-service/api/v1/customers/$CID_B"
probe "read the customer by username" GET "/customer-service/api/v1/customers/username/cipayee"
probe "change the customer record" PUT "/customer-service/api/v1/customers/$CID_B" '{"firstName":"Not B","lastName":"Not B","username":"second-b","email":"second-b@example.com","phone":"01000000000","address":"Somewhere"}'
probe "change the customer's language" PUT "/customer-service/api/v1/customers/$CID_B/language" '{"language":"ar"}'
probe "delete the customer record" DELETE "/customer-service/api/v1/customers/$CID_B"
probe "read the ticket" GET "/customer-service/api/v1/tickets/$TICKET_B"
probe "reply to the ticket" POST "/customer-service/api/v1/tickets/$TICKET_B/replies" '{"body":"A reply from someone else"}'
probe "close the ticket" PUT "/customer-service/api/v1/tickets/$TICKET_B/close"
if [ -n "$CHEQUE_B" ]; then
    probe "cancel the cheque book request" PUT "/customer-service/api/v1/cheque-book-requests/$CHEQUE_B/cancel"
fi
probe "withdraw the details change" PUT "/customer-service/api/v1/details-changes/$DETAILS_B/withdraw"

say ""
say "--- and the money is still where it was ---"
BALANCE_AFTER=$(balance_of "$B" "$CID_B")
if [ "$BALANCE_BEFORE" != "$BALANCE_AFTER" ]; then
    say "FAIL the second customer's balance moved during the sweep: $BALANCE_BEFORE -> $BALANCE_AFTER"
    FAILURES=$((FAILURES + 1))
else
    say "the second customer's balance is still $BALANCE_AFTER"
fi

say ""
say "--- the sweep leaves the operations screens as it found them ---"
if [ -n "$LOAN_B" ]; then
    request PUT "/loan-service/api/v1/loans/$LOAN_B/reject" "$ADMIN" > /dev/null || true
    request GET "/loan-service/api/v1/loans/status/PENDING" "$ADMIN" > /dev/null
    still_pending=$(python3 -c "
import json
answer = json.load(open('$BODY'))
rows = answer if isinstance(answer, list) else (answer.get('data') or [])
print(len([row for row in rows if isinstance(row, dict) and str(row.get('id')) == '$LOAN_B']))
" 2>/dev/null || echo unknown)
    say "pending loan applications the operations screen will show: $(python3 -c "
import json
answer = json.load(open('$BODY'))
rows = answer if isinstance(answer, list) else (answer.get('data') or [])
print([(row.get('id'), row.get('amount'), row.get('customerId')) for row in rows if isinstance(row, dict)])
" 2>/dev/null || echo unknown)"
    if [ "$still_pending" = "0" ]; then
        say "no loan application of the sweep is left pending for the operations screen"
    else
        say "FAIL the sweep left loan $LOAN_B pending on the operations screen"
        FAILURES=$((FAILURES + 1))
    fi
fi

say ""
if [ "$FAILURES" -ne 0 ]; then
    say "FAIL $FAILURES of $CHECKED checks answered to the wrong customer"
    exit 1
fi
say "ok   $CHECKED checks: no endpoint answered to the wrong customer"
