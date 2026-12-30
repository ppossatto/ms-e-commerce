#!/usr/bin/env bash
# Starts and stops the local infrastructure (infra/compose.yaml). The data is always kept.
# Usage (from the repository root):
#   ./scripts/infra.sh start                   # Postgres, Kafka, Keycloak...
#   ./scripts/infra.sh start --observability   # the same, and Grafana, Prometheus...
#   ./scripts/infra.sh stop                    # everything
#
# "start" also adds what a new service needs: its password in infra/.env, and its role and schema in Postgres.
set -euo pipefail

usage() {
  echo "Usage: $0 start [--observability] | stop" >&2
  exit 1
}

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SCHEMAS_FILE="$ROOT/infra/data/postgres/init/01-schemas.sh"

# Compose prefers the variables exported in the terminal to infra/.env, and they can be old ones
while IFS='=' read -r name _; do
  [[ "$name" =~ ^[A-Z0-9_]+$ ]] && unset "$name"
done < "$ROOT/infra/.env.example"

# 01-schemas.sh runs only when the volume is empty. This creates what was added to it later.
create_missing_schemas() {
  # shellcheck source=/dev/null
  source "$ROOT/infra/.env"
  local psql=(docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -qAt -U "$POSTGRES_USER" -d "$POSTGRES_DB")
  local existing role variable
  existing="$("${psql[@]}" -c 'SELECT rolname FROM pg_roles' < /dev/null)"
  while read -r role variable; do
    grep -qx "$role" <<< "$existing" && continue
    "${psql[@]}" --single-transaction <<< "CREATE ROLE $role LOGIN PASSWORD '${!variable}';
      CREATE SCHEMA $role AUTHORIZATION $role;"
    echo "Postgres: created the role and the schema $role"
  done < <(sed -nE "s/^ *CREATE ROLE ([a-z0-9_]+) LOGIN PASSWORD '\\$\{([A-Z0-9_]+)\}';$/\1 \2/p" "$SCHEMAS_FILE")
}

case "${1:-}" in
  start)
    profile=()
    case "${2:-}" in
      "") ;;
      --observability) profile=(--profile observability) ;;
      *) usage ;;
    esac
    "$ROOT/scripts/create-env.sh"
    cd "$ROOT/infra"
    docker compose up -d --wait postgres
    create_missing_schemas
    docker compose "${profile[@]}" up -d
    ;;
  stop)
    cd "$ROOT/infra"
    docker compose --profile observability stop
    ;;
  *) usage ;;
esac
