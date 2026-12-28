#!/usr/bin/env bash
#
# Waits until every service is registered with the registry and answers through the gateway.
#
# A journey that starts before the stack is up is a red run for a reason that has nothing to do
# with the code: the browser registers a customer while the customer service is still booting, the
# user service asks the registry for an instance that is not there yet, and the journey dies at its
# first step. This gate makes that wait explicit, says which service it is waiting on, and gives up
# with a clear failure instead of letting the run fail somewhere unrelated.
#
# Two things are checked per service, because they fail separately:
#   - the registry lists an instance, which is what a Feign call needs; the customer service took
#     over a minute to boot in one run, and nothing else was wrong with it;
#   - the service answers its health through the gateway, which is what the browser and the smoke
#     calls use.
#
# Usage: scripts/wait-for-stack.sh   (GATEWAY, REGISTRY, FRONTEND and TIMEOUT_SECONDS override the defaults)
set -uo pipefail

GATEWAY=${GATEWAY:-http://localhost:8888}
REGISTRY=${REGISTRY:-http://localhost:8761}
FRONTEND=${FRONTEND:-http://localhost:4200}
TIMEOUT_SECONDS=${TIMEOUT_SECONDS:-420}
INTERVAL_SECONDS=${INTERVAL_SECONDS:-5}

# Every service the journey can touch, by the name it registers under.
SERVICES="user customer account transaction card loan notification admin"

registered() {
  curl -fsS -m 3 "$REGISTRY/eureka/apps/$1" 2>/dev/null | grep -q "<instance>"
}

# The health code, so the wait says what the service actually answered: a 404 means the service
# has no health endpoint at all, a 503 means the gateway cannot reach it, and UP means it is ready.
health_code() {
  curl -s -o /dev/null -m 3 -w "%{http_code}" "$GATEWAY/$1/actuator/health" 2>/dev/null || echo 000
}

# "Answering" means the gateway reached a live service. A 200 that says UP is the clearest yes; a
# service that does not expose health, or answers it with a refusal, still proves it is up and
# reachable, which is what the journey needs. A 502, 503, 504 or no answer at all means the gateway
# could not reach it, and that is the case this gate exists to wait out.
answering() {
  code=$(health_code "$1")
  case "$code" in
    200)
      curl -fsS -m 3 "$GATEWAY/$1/actuator/health" 2>/dev/null | grep -q '"status":"UP"'
      ;;
    502 | 503 | 504 | 000)
      return 1
      ;;
    *)
      return 0
      ;;
  esac
}

deadline=$(( $(date +%s) + TIMEOUT_SECONDS ))
waiting_on=""
while :; do
  waiting_on=""
  for service in $SERVICES; do
    app=$(echo "$service" | tr '[:lower:]' '[:upper:]')-SERVICE
    if ! registered "$app"; then
      waiting_on="$service-service is not registered yet"
      break
    fi
    if ! answering "$service-service"; then
      waiting_on="$service-service is registered but its health through the gateway answered HTTP $(health_code "$service-service")"
      break
    fi
  done

  if [ -z "$waiting_on" ] && ! curl -fsS -m 3 "$FRONTEND/" >/dev/null 2>&1; then
    waiting_on="the frontend is not answering"
  fi

  if [ -z "$waiting_on" ]; then
    echo "every service is registered and answering; the journey can start"
    exit 0
  fi

  if [ "$(date +%s)" -ge "$deadline" ]; then
    echo "FAIL gave up after ${TIMEOUT_SECONDS}s waiting for: $waiting_on"
    echo "registered applications at this point:"
    curl -s -m 5 "$REGISTRY/eureka/apps" 2>/dev/null | grep -o "<name>[A-Z0-9-]*</name>" | sed 's/<[^>]*>//g' | sort -u || true
    echo "what each service answered last:"
    for service in $SERVICES; do
      echo "  $service-service: HTTP $(health_code "$service-service")"
    done
    exit 1
  fi

  echo "waiting: $waiting_on"
  sleep "$INTERVAL_SECONDS"
done
