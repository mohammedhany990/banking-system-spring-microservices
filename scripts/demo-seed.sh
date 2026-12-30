#!/usr/bin/env bash
#
# The demo bank: seven customers with the money, the history and the paperwork a real branch
# would show, built through the bank's own API so every balance, ledger posting, notification
# and audit line is the bank's own work rather than a row inserted behind its back.
#
# The data is fixed: the same names, the same amounts, the same order every run. Only the dates
# move, because a statement has to read as if it were written this week. After the API has done
# its work the rows are back-dated across six months, which is the one thing the API cannot do.
#
# Usage: bash scripts/demo-seed.sh    (needs the stack up and ADMIN_PASSWORD set)

set -euo pipefail
trap 'echo "FAILED at line $LINENO: $BASH_COMMAND"' ERR

GW=${GW:-http://localhost:8888}
ADMIN_PASSWORD=${ADMIN_PASSWORD:-12345678}
PASSWORD='Passw0rd!123'
BODY=$(mktemp)
MONTHS=6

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

must() {
    local what=$1 code=$2
    case "$code" in
        2*) return 0 ;;
        *) say "FAIL $what -> HTTP $code $(body)"; exit 1 ;;
    esac
}

sql() {
    docker compose exec -T postgres psql -U "${DB_USERNAME:-banking}" -d "$1" -v ON_ERROR_STOP=1 -tAc "$2"
}

sign_in() {
    local email=$1 password=$2 token="" attempt
    for attempt in $(seq 1 20); do
        request POST /user-service/api/v1/auth/login "" "{\"email\":\"$email\",\"password\":\"$password\"}" > /dev/null
        token=$(field data.accessToken)
        [ -n "$token" ] && { printf '%s' "$token"; return 0; }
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

register() {
    local email=$1 name=$2 username=$3 code
    code=$(request POST /user-service/api/v1/auth/register "" \
        "{\"fullName\":\"$name\",\"username\":\"$username\",\"email\":\"$email\",\"password\":\"$PASSWORD\"}")
    case "$code" in
        200|201) ;;
        409) return 0 ;;
        *) say "FAIL $email could not register -> HTTP $code $(body)"; exit 1 ;;
    esac
    bash scripts/verify-email.sh "$email" > /dev/null \
        || { say "FAIL the confirmation code for $email never arrived"; exit 1; }
}

open_account() {
    local token=$1 name=$2 national_id=$3 dob=$4 address=$5 city=$6 phone=$7 type=$8
    local application account="" attempt
    for attempt in $(seq 1 24); do
        request POST /account-service/api/v1/accounts/applications "$token" \
            "{\"fullName\":\"$name\",\"nationalId\":\"$national_id\",\"dateOfBirth\":\"$dob\",\"address\":\"$address\",\"city\":\"$city\",\"contactPhone\":\"$phone\",\"accountType\":\"$type\"}" > /dev/null
        application=$(field data.id)
        if [ -n "$application" ]; then
            request POST "/account-service/api/v1/admin/accounts/applications/$application/decision" "$ADMIN" \
                '{"approved":true,"reason":"Documents checked at the branch"}' > /dev/null
            account=$(field data.id)
            [ -n "$account" ] && { printf '%s' "$account"; return 0; }
        fi
        sleep 3
    done
    say "FAIL no $type account opened for $name: $(body)"
    return 1
}

accounts_of() {
    local token=$1 customer=$2
    request GET "/account-service/api/v1/accounts/customer/$customer" "$token" > /dev/null
}

account_number() {
    local token=$1 account=$2
    request GET "/account-service/api/v1/accounts/$account" "$token" > /dev/null
    field data.accountNumber
}

pay_in() {
    local account=$1 amount=$2 reference=$3 narration=$4
    local code
    code=$(request POST /admin-service/api/v1/admin/teller/deposits "$ADMIN" \
        "{\"accountId\":$account,\"amount\":$amount,\"source\":\"INCOMING_TRANSFER\",\"reference\":\"$reference\",\"narration\":\"$narration\"}" \
        "demo-in-$reference")
    must "the deposit $reference" "$code"
}

spend() {
    local token=$1 account=$2 amount=$3 description=$4 key=$5
    local code
    code=$(request POST /transaction-service/api/v1/transactions/withdraw "$token" \
        "{\"accountId\":$account,\"amount\":$amount,\"description\":\"$description\"}" "$key")
    must "the withdrawal $key" "$code"
}

send() {
    local token=$1 from=$2 to_number=$3 amount=$4 description=$5 key=$6
    local code
    code=$(request POST /transaction-service/api/v1/transactions/transfer-to-account "$token" \
        "{\"fromAccountId\":$from,\"toAccountNumber\":\"$to_number\",\"amount\":$amount,\"description\":\"$description\"}" "$key")
    must "the transfer $key" "$code"
}

bill() {
    local token=$1 account=$2 biller=$3 reference=$4 amount=$5 key=$6
    local code
    code=$(request POST /transaction-service/api/v1/bill-payments "$token" \
        "{\"accountId\":$account,\"billerCode\":\"$biller\",\"billReference\":\"$reference\",\"amount\":$amount}" "$key")
    must "the bill payment $key" "$code"
}

issue_card() {
    local token=$1 account=$2 network=$3
    request POST /card-service/api/v1/cards "$token" \
        "{\"accountId\":$account,\"cardType\":\"DEBIT\",\"cardNetwork\":\"$network\"}" > /dev/null
    field data.id
}

card_purchase() {
    local token=$1 card=$2 merchant=$3 amount=$4
    request POST "/card-service/api/v1/cards/$card/authorisations" "$token" \
        "{\"merchant\":\"$merchant\",\"amount\":$amount,\"currency\":\"EGP\"}" > /dev/null
}

loan_of() {
    local token=$1 customer=$2
    request GET "/loan-service/api/v1/loans/customer/$customer" "$token" > /dev/null
    field 0.id
}

repayments_of() {
    local token=$1 loan=$2
    request GET "/loan-service/api/v1/loans/$loan/repayment-schedule" "$token" > /dev/null
}

back_date() {
    local customer_ids=$1
    sql transaction "
with ranked as (
    select id,
           row_number() over (partition by account_id order by id) as position,
           count(*) over (partition by account_id) as total
      from transactions
     where customer_id in ($customer_ids)
)
update transactions t
   set transaction_date = date_trunc('day', now())
                          - ((ranked.total - ranked.position) * interval '4 days')
                          - interval '1 day'
  from ranked
 where t.id = ranked.id
   and t.transaction_date > date_trunc('day', now()) - interval '7 days'" > /dev/null
    sql transaction "
update ledger_entries e
   set entry_date = t.transaction_date
  from transactions t
 where t.ledger_entry_id = e.id
   and t.customer_id in ($customer_ids)" > /dev/null
    sql transaction "
update ledger_postings p
   set posted_at = e.entry_date
  from ledger_entries e
 where p.entry_id = e.id
   and e.id in (select ledger_entry_id from transactions where customer_id in ($customer_ids))" > /dev/null
    sql notification "
update notifications n
   set created_at = coalesce(
       (select t.transaction_date from transactions t
         where t.customer_id = n.customer_id
         order by abs(extract(epoch from (t.transaction_date - n.created_at)))
         limit 1),
       n.created_at)
 where n.customer_id in ($customer_ids)" > /dev/null
    sql card "
update card_authorisations
   set occurred_at = occurred_at - interval '150 days'" > /dev/null
}

say "--- the demo bank ---"
ADMIN=$(sign_in admin@admin.com "$ADMIN_PASSWORD")

CUSTOMERS=(
"ahmed.hassan@example.com|Ahmed Mohamed Hassan|ahmed.hassan|28803140101234|1988-03-14|14 El Nasr Street, Nasr City|Cairo|01001234567|24500|SAVINGS|182400|120000|24|3"
"mona.elsayed@example.com|Mona Ibrahim El-Sayed|mona.elsayed|29107220204567|1991-07-22|8 El Horreya Road, Heliopolis|Cairo|01102345678|31200|SAVINGS|96750|0|0|0"
"youssef.abdelrahman@example.com|Youssef Kamal Abdelrahman|youssef.abdelrahman|28511050307890|1985-11-05|3 Sphinx Street, Mohandessin|Giza|01203456789|18900|FIXED_DEPOSIT|250000|0|0|0"
"nourhan.mostafa@example.com|Nourhan Adel Mostafa|nourhan.mostafa|29504210411234|1995-04-21|22 El Geish Street, Sporting|Alexandria|01004567890|27600|SAVINGS|64300|80000|18|0"
"karim.fahmy@example.com|Karim Samir Fahmy|karim.fahmy|28209180513456|1982-09-18|5 Nile Corniche, Maadi|Cairo|01105678901|42800|SAVINGS|310500|60000|12|6"
"hoda.nabil@example.com|Hoda Tarek Nabil|hoda.nabil|29312030215678|1993-12-03|17 El Merghany Street, Heliopolis|Cairo|01206789012|21400|SAVINGS|45900|0|0|0"
"samir.fathy@example.com|Samir Fathy Abdelaziz|samir.fathy|27906250717901|1979-06-25|31 Giza Street, Dokki|Giza|01007890123|35000|SAVINGS|128000|0|0|0"
)

DECLARED=""
for record in "${CUSTOMERS[@]}"; do
    IFS='|' read -r email name username national dob address city phone salary savings_type savings_amount loan_amount loan_term paid_installments <<< "$record"
    say ""
    say "--- $name ---"
    register "$email" "$name" "$username"
    TOKEN=$(sign_in "$email" "$PASSWORD")
    CID=$(customer_of "$TOKEN")
    SALARY_ACCOUNT=$(open_account "$TOKEN" "$name" "$national" "$dob" "$address" "$city" "$phone" CURRENT)
    OTHER_ACCOUNT=$(open_account "$TOKEN" "$name" "$national" "$dob" "$address" "$city" "$phone" "$savings_type")
    SALARY_NUMBER=$(account_number "$TOKEN" "$SALARY_ACCOUNT")
    OTHER_NUMBER=$(account_number "$TOKEN" "$OTHER_ACCOUNT")
    say "salary account $SALARY_NUMBER, $savings_type $OTHER_NUMBER"

    if [ -z "$DECLARED" ]; then DECLARED="$CID"; else DECLARED="$DECLARED,$CID"; fi
    eval "CID_${username//./_}=$CID"
    eval "TOKEN_${username//./_}=\$TOKEN"
    eval "SALARY_${username//./_}=$SALARY_ACCOUNT"
    eval "OTHER_${username//./_}=$OTHER_ACCOUNT"
    eval "SALARYNUM_${username//./_}=$SALARY_NUMBER"
    eval "OTHERNUM_${username//./_}=$OTHER_NUMBER"

    pay_in "$SALARY_ACCOUNT" "$salary" "OPEN-$username" "Opening deposit"
    if [ "$savings_type" = "FIXED_DEPOSIT" ]; then
        pay_in "$OTHER_ACCOUNT" "$savings_amount" "FD-$username" "Fixed deposit placed for twelve months"
    else
        pay_in "$OTHER_ACCOUNT" "$savings_amount" "SAV-$username" "Savings brought over from another bank"
    fi
done

LANDLORD_NUMBER=$(eval echo "\$SALARYNUM_samir_fathy")
[ -n "$LANDLORD_NUMBER" ] || { say "FAIL the landlord account was not opened"; exit 1; }

say ""
say "--- six months of ordinary life ---"
for month in $(seq 1 "$MONTHS"); do
    for record in "${CUSTOMERS[@]}"; do
        IFS='|' read -r email name username national dob address city phone salary savings_type savings_amount loan_amount loan_term paid_installments <<< "$record"
        [ "$username" = "samir.fathy" ] && continue
        key=${username//./_}
        TOKEN=$(eval echo "\$TOKEN_$key")
        SALARY_ACCOUNT=$(eval echo "\$SALARY_$key")
        OTHER_ACCOUNT=$(eval echo "\$OTHER_$key")
        OTHER_NUMBER=$(eval echo "\$OTHERNUM_$key")
        tag="$username-m$month"
        pay_in "$SALARY_ACCOUNT" "$salary" "SAL-$tag" "Salary for the month, transferred by the employer"
        send "$TOKEN" "$SALARY_ACCOUNT" "$LANDLORD_NUMBER" 6500 "Rent" "rent-$tag"
        bill "$TOKEN" "$SALARY_ACCOUNT" ELEC "ELEC-$tag" 486 "elec-$tag"
        bill "$TOKEN" "$SALARY_ACCOUNT" WATER "WATER-$tag" 132 "water-$tag"
        bill "$TOKEN" "$SALARY_ACCOUNT" INTERNET "NET-$tag" 450 "net-$tag"
        spend "$TOKEN" "$SALARY_ACCOUNT" 1200 "ATM withdrawal - Nasr City" "atm-$tag"
        spend "$TOKEN" "$SALARY_ACCOUNT" 845 "Card purchase - Carrefour City Stars" "shop-$tag"
        if [ "$savings_type" != "FIXED_DEPOSIT" ]; then
            send "$TOKEN" "$SALARY_ACCOUNT" "$OTHER_NUMBER" 3000 "Monthly saving" "sav-$tag"
        fi
    done
done
say "six months of salary, rent, bills, cash and card spending are in"

say ""
say "--- the paperwork ---"
for record in "${CUSTOMERS[@]}"; do
    IFS='|' read -r email name username national dob address city phone salary savings_type savings_amount loan_amount loan_term paid_installments <<< "$record"
    [ "$username" = "samir.fathy" ] && continue
    key=${username//./_}
    TOKEN=$(eval echo "\$TOKEN_$key")
    CID=$(eval echo "\$CID_$key")
    SALARY_ACCOUNT=$(eval echo "\$SALARY_$key")
    OTHER_NUMBER=$(eval echo "\$OTHERNUM_$key")

    CARD=$(issue_card "$TOKEN" "$SALARY_ACCOUNT" VISA)
    if [ -n "$CARD" ]; then
        request PUT "/card-service/api/v1/cards/$CARD/limits" "$TOKEN" \
            '{"perTransactionLimit":20000,"periodLimit":60000,"periodType":"MONTHLY"}' > /dev/null
        card_purchase "$TOKEN" "$CARD" "Breadfast" 210
        card_purchase "$TOKEN" "$CARD" "Uber" 95
        card_purchase "$TOKEN" "$CARD" "Amazon Egypt" 1340
        eval "CARD_$key=$CARD"
    fi

    request POST /transaction-service/api/v1/beneficiaries "$TOKEN" \
        "{\"accountNumber\":\"$LANDLORD_NUMBER\",\"nickname\":\"Landlord\"}" > /dev/null

    if [ "$loan_amount" != "0" ]; then
        request POST /loan-service/api/v1/loans/apply "$TOKEN" \
            "{\"customerId\":$CID,\"accountId\":$SALARY_ACCOUNT,\"amount\":$loan_amount,\"termInMonths\":$loan_term}" > /dev/null
        LOAN=$(loan_of "$TOKEN" "$CID")
        if [ -n "$LOAN" ] && [ "$paid_installments" != "0" ]; then
            request POST "/admin-service/api/v1/admin/loans/$LOAN/decision" "$ADMIN" \
                '{"approved":true,"reason":"Income and record checked"}' > /dev/null
            for installment in $(seq 1 "$paid_installments"); do
                request POST "/loan-service/api/v1/loans/$LOAN/repayments/$installment/pay" "$TOKEN" \
                    "{\"accountId\":$SALARY_ACCOUNT}" > /dev/null
            done
        fi
        say "$name: loan $loan_amount over $loan_term months, $paid_installments paid"
    fi
done

say ""
say "--- the branch's own work ---"
request POST "/account-service/api/v1/admin/accounts/customer/$(eval echo \$CID_mona_elsayed)/freeze" "$ADMIN" \
    '{"reason":"Documents under review at the branch"}' > /dev/null
say "the bank froze Mona's accounts"
request PUT "/card-service/api/v1/cards/$(eval echo \$CARD_karim_fahmy)/block" "$(eval echo \$TOKEN_karim_fahmy)" > /dev/null
say "Karim reported his card lost and it was blocked"
request PUT "/card-service/api/v1/cards/$(eval echo \$CARD_hoda_nabil)/freeze" "$(eval echo \$TOKEN_hoda_nabil)" > /dev/null
say "Hoda froze her card while she travels"

request POST /customer-service/api/v1/tickets "$(eval echo \$TOKEN_ahmed_hassan)" \
    '{"subject":"Card not working abroad","description":"The card is refused at the hotel desk.","category":"CARD"}' > /dev/null
request POST /customer-service/api/v1/cheque-book-requests "$(eval echo \$TOKEN_ahmed_hassan)" \
    "{\"accountId\":$(eval echo \$SALARY_ahmed_hassan),\"leaves\":25}" > /dev/null
request POST /transaction-service/api/v1/standing-orders "$(eval echo \$TOKEN_ahmed_hassan)" \
    "{\"fromAccountId\":$(eval echo \$SALARY_ahmed_hassan),\"toAccountNumber\":\"$LANDLORD_NUMBER\",\"amount\":6500,\"description\":\"Rent\",\"frequency\":\"MONTHLY\",\"firstExecutionDate\":\"$(date -d '+20 days' +%Y-%m-%d)\"}" > /dev/null
say "a support ticket, a cheque book request and a standing order for the rent"

say ""
say "--- back-dating six months of rows ---"
back_date "$DECLARED"
say "dates spread across the last six months"

say ""
say "--- the demo bank is ready ---"
say "customers: 7, accounts: 14, six months of statements, three cards in three states,"
say "two loans part paid and one application waiting for a decision, one customer frozen by the bank"
say "the customer to sign in as: ahmed.hassan@example.com / $PASSWORD"
