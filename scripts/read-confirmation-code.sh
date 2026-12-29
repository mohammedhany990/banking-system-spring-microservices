#!/usr/bin/env bash
set -euo pipefail

EMAIL="${1:?usage: read-confirmation-code.sh <email>}"
MAILHOG="${MAILHOG_URL:-http://localhost:8025}"
WAIT="${MAILHOG_WAIT_SECONDS:-90}"

code=""
for attempt in $(seq 1 $(( WAIT / 3 + 1 ))); do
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

[ -n "$code" ] || { echo "FAIL no confirmation code email arrived for $EMAIL within ${WAIT}s" >&2; exit 1; }
printf '%s\n' "$code"
