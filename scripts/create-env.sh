#!/usr/bin/env bash
# Creates infra/.env from infra/.env.example, with a random value for every empty variable.
# When infra/.env already exists, it only adds the variables that are missing.
# Usage (from the repository root): ./scripts/create-env.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ENV_FILE="$ROOT/infra/.env"
EXISTS=false
[ -e "$ENV_FILE" ] && EXISTS=true

umask 077 # only the current user can read it
touch "$ENV_FILE"
# Without a line break at the end, the next variable would be joined to the last one
[ -z "$(tail -c 1 "$ENV_FILE")" ] || echo >> "$ENV_FILE"

while IFS= read -r line; do
  if [[ "$line" =~ ^([A-Z0-9_]+)=(.*)$ ]]; then
    name="${BASH_REMATCH[1]}"
    grep -q "^$name=" "$ENV_FILE" && continue
    # Letters and digits only: Compose and the shell read them in the same way
    [ -n "${BASH_REMATCH[2]}" ] || line+="$(openssl rand -hex 20)"
    echo "infra/.env: added $name"
  elif $EXISTS; then
    continue # comments and empty lines
  fi
  printf '%s\n' "$line" >> "$ENV_FILE"
done < "$ROOT/infra/.env.example"
