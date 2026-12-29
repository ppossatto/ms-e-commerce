#!/usr/bin/env bash
# Creates infra/.env from infra/.env.example, with a random value for every empty variable.
# It never changes an existing infra/.env.
# Usage (from the repository root): ./scripts/create-env.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ENV_FILE="$ROOT/infra/.env"

[ -e "$ENV_FILE" ] && { echo "infra/.env already exists: nothing changed." >&2; exit 1; }

umask 077 # only the current user can read it
while IFS= read -r line; do
  if [[ "$line" =~ ^[A-Z_]+=$ ]]; then
    # Letters and digits only: Compose and the shell read them in the same way
    line+="$(openssl rand -hex 20)"
  fi
  printf '%s\n' "$line"
done < "$ROOT/infra/.env.example" > "$ENV_FILE"

echo "Created infra/.env"
