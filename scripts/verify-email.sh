#!/usr/bin/env bash
set -euo pipefail

EMAIL="${1:?usage: verify-email.sh <email>}"
GATEWAY="${GATEWAY:-http://localhost:8888}"
MAILHOG="${MAILHOG_URL:-http://localhost:8025}"

code=""
for attempt in $(seq 1 40); do
  code=$(python3 - "$MAILHOG" "$EMAIL" <<'PY'
import json, re, sys, urllib.request
mailhog, email = sys.argv[1], sys.argv[2].lower()
try:
    body = json.load(urllib.request.urlopen(mailhog + "/api/v2/messages?limit=80", timeout=10))
except Exception:
    sys.exit(0)
for item in body.get("items", []):
    to = [str(t.get("Mailbox", "")) + "@" + str(t.get("Domain", "")) for t in (item.get("To") or [])]
    if email not in [address.lower() for address in to]:
        continue
    subject = " ".join(item.get("Content", {}).get("Headers", {}).get("Subject", []))
    if not re.search(r"confirm your email|أكّد عنوان بريدك", subject, re.I):
        continue
    raw = str(item.get("Content", {}).get("Body", ""))
    raw = re.sub(r"=\r?\n", "", raw).replace("=3D", "=").replace("=3d", "=")
    found = re.search(r'data-email-code="1"[^>]*>\s*(\d{6})', raw)
    if found:
        print(found.group(1))
        sys.exit(0)
PY
)
  if [ -n "$code" ]; then break; fi
  sleep 3
done
[ -n "$code" ] || { echo "FAIL no confirmation code email arrived for $EMAIL"; exit 1; }
echo "ok   the confirmation code for $EMAIL was read from the inbox"

response=$(curl -s -w "\n%{http_code}" -X POST "$GATEWAY/user-service/api/v1/auth/verify-email" \
  -H "Content-Type: application/json" -d "{\"email\":\"$EMAIL\",\"code\":\"$code\"}")
status=$(printf '%s' "$response" | tail -1)
body=$(printf '%s' "$response" | sed '$d')
echo "verify-email -> HTTP $status"
[ "$status" = "200" ] || { echo "FAIL $body"; exit 1; }
printf '%s' "$body" | python3 -c "import sys,json; d=json.load(sys.stdin)['data']; assert d['accessToken'], d; print('ok   confirmed and signed in as customer', d.get('customerId'))"
