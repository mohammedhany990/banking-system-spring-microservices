#!/usr/bin/env bash
set -uo pipefail

env_file=${1:-.env}
declare -A env_values=()
issues=0

if [[ -f "$env_file" ]]; then
  while IFS= read -r line || [[ -n "$line" ]]; do
    [[ "$line" =~ ^[[:space:]]*([A-Za-z_][A-Za-z0-9_]*)[[:space:]]*=(.*)$ ]] || continue
    name=${BASH_REMATCH[1]}
    value=${BASH_REMATCH[2]}
    if [[ $value == \"* ]]; then
      value=${value:1}
      [[ $value == *\"* ]] && value=${value%%\"*}
    elif [[ $value == \'* ]]; then
      value=${value:1}
      [[ $value == *\'* ]] && value=${value%%\'*}
    else
      value=${value%%\ \#*}
    fi
    value="${value#"${value%%[![:space:]]*}"}"
    value="${value%"${value##*[![:space:]]}"}"
    env_values["$name"]=$value
  done < "$env_file"
fi

get_value() {
  local name=$1
  if [[ -v $name ]]; then
    printf '%s' "${!name}"
  else
    printf '%s' "${env_values[$name]-}"
  fi
}

check_secret() {
  local name=$1
  local value
  value=$(get_value "$name")
  [[ -z "$value" ]] && return
  case "$value" in
    change-me*|banking-dev-mode-insecure-*|banking-internal-dev-token|local-internal-notification-token)
      printf '%s uses a value this repository publishes, which the stack refuses. Choose a different value or leave it empty to generate one.\n' "$name"
      issues=$((issues + 1))
      ;;
  esac
  if [[ ${#value} -lt 32 ]]; then
    printf '%s is shorter than 32 characters, which the stack refuses. Leave it empty to generate one or set at least 32 characters.\n' "$name"
    issues=$((issues + 1))
  fi
}

for name in DB_PASSWORD RABBITMQ_PASSWORD REDIS_PASSWORD; do
  if [[ -z "$(get_value "$name")" ]]; then
    printf '%s is empty. Set it in %s before starting the stack.\n' "$name" "$env_file"
    issues=$((issues + 1))
  fi
done

check_secret JWT_SECRET
check_secret INTERNAL_SERVICE_TOKEN
notification_token=$(get_value INTERNAL_NOTIFICATION_TOKEN)
if [[ -z "$notification_token" ]]; then
  check_secret PASSWORD_RESET_NOTIFICATION_TOKEN
else
  check_secret INTERNAL_NOTIFICATION_TOKEN
fi
check_secret TOTP_SECRET_KEY
check_secret EMAIL_VERIFICATION_HASH_KEY

admin_password=$(get_value ADMIN_PASSWORD)
if [[ "$admin_password" == '12345678' ]]; then
  printf 'ADMIN_PASSWORD is 12345678, which the stack refuses because this repository published it. Choose your own password, or leave it empty to generate one and retrieve it with `docker compose run --rm --entrypoint cat secrets-init /run/banking-secrets/admin_password`.\n'
  issues=$((issues + 1))
fi

if (( issues > 0 )); then
  printf 'Environment check found %d problem(s). Fix them before running docker compose up.\n' "$issues"
  exit 1
fi

printf 'Environment check passed.\n'
