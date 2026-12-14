#!/usr/bin/env bash
set -uo pipefail

if [[ $# -eq 0 ]]; then
  echo "Usage: gradle-with-retry.sh <command> [args...]" >&2
  exit 2
fi

max_attempts=4
log_file=$(mktemp)
trap 'rm -f "$log_file"' EXIT

for attempt in 1 2 3 4; do
  : > "$log_file"
  "$@" 2>&1 | tee "$log_file"
  statuses=("${PIPESTATUS[@]}")
  status=${statuses[0]}
  tee_status=${statuses[1]}

  if [[ $status -eq 0 ]]; then
    exit "$tee_status"
  fi

  if ! grep -Eq 'Received status code (408|429|5[0-9][0-9]) from server|HTTP (408|429|5[0-9][0-9])|Too Many Requests|Read timed out|Connection (reset|timed out)|UnknownHostException|Temporary failure in name resolution' "$log_file"; then
    exit "$status"
  fi

  if [[ $attempt -eq $max_attempts ]]; then
    echo "Gradle failed with a transient repository/network error after $max_attempts attempts." >&2
    exit "$status"
  fi

  case $attempt in
    1) delay=30 ;;
    2) delay=60 ;;
    *) delay=120 ;;
  esac
  next_attempt=$((attempt + 1))
  echo "Gradle encountered a transient repository/network error; retrying in ${delay}s (attempt ${next_attempt}/${max_attempts})." >&2
  sleep "$delay"
done
