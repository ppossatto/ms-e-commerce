#!/usr/bin/env bash
# Runs a service with the "local" profile and the passwords of infra/.env.
# Usage (from the repository root): ./scripts/run-local.sh catalog-service [maven arguments]
set -euo pipefail

NAME="${1:?Usage: $0 <service-name> [maven arguments]  (e.g. catalog-service)}"
shift
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=lib/template.sh
source "$ROOT/scripts/lib/template.sh"

[ -f "$ROOT/services/$NAME/pom.xml" ] || { echo "Unknown service: $NAME" >&2; exit 1; }
[ -f "$ROOT/infra/.env" ] || { echo "infra/.env does not exist. Run ./scripts/infra.sh start" >&2; exit 1; }

# shellcheck source=/dev/null
source "$ROOT/infra/.env"
derive_names "$NAME"
DB_PASSWORD_VARIABLE="${UPPER}_DB_PASSWORD"
CLIENT_SECRET_VARIABLE="${UPPER}_CLIENT_SECRET" # only the services that call others have one

# Only what the service needs, not every password of the stack
export DB_PASSWORD="${!DB_PASSWORD_VARIABLE:-}"
export CLIENT_SECRET="${!CLIENT_SECRET_VARIABLE:-}"
export RUSTFS_ACCESS_KEY RUSTFS_SECRET_KEY

cd "$ROOT/services/$NAME"
exec mvn spring-boot:test-run -Dspring-boot.run.profiles=local "$@"
