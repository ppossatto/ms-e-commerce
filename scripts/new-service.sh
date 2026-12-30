#!/usr/bin/env bash
# Creates a new service from services/_template.
# Usage (from the repository root): ./scripts/new-service.sh order-service
#
# For "order-service" it generates:
#   directory/artifactId : services/order-service
#   package              : com.ppossatto.order
#   role and schema      : order_svc
#   main class           : OrderApplication
#   CI workflow          : .github/workflows/order-service.yml (build, test, Sonar, image on release tag)
# and registers the role/schema in Postgres init and the password in .env.example.
set -euo pipefail

NAME="${1:?Usage: $0 <service-name>  (e.g. order-service)}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=lib/template.sh
source "$ROOT/scripts/lib/template.sh"
SRC="$ROOT/$TEMPLATE_PATH"
DEST="$ROOT/services/$NAME"
SCHEMAS_FILE="$ROOT/infra/data/postgres/init/01-schemas.sh"
ENV_FILE="$ROOT/infra/.env.example"

[[ "$NAME" =~ ^[a-z][a-z0-9-]*$ ]] || { echo "Invalid name: use lowercase letters, digits and hyphens." >&2; exit 1; }
[[ "$NAME" == _* ]] && { echo "Names starting with '_' are reserved." >&2; exit 1; }
[ -e "$DEST" ] && { echo "Already exists: $DEST" >&2; exit 1; }

derive_names "$NAME"
PKG_DIR="src/main/java/$BASE_PKG_DIR/$PKG"
TEST_DIR="src/test/java/$BASE_PKG_DIR/$PKG"

# ---------------------------------------------------------------- 1. Copy template
render_template "$SRC" "$DEST" "$NAME"

# Remember which template version this service was generated from (used by sync-service.sh).
REF="$(template_tree "$ROOT" HEAD)"
if [ -n "$REF" ] && [ -z "$(git -C "$ROOT" status --porcelain -- "$TEMPLATE_PATH")" ]; then
  echo "$REF" > "$DEST/$TEMPLATE_REF_FILE"
else
  echo "Warning: services/_template has uncommitted changes (or this is not a git repo);" >&2
  echo "         $TEMPLATE_REF_FILE not written, so sync-service.sh will need --from <commit>." >&2
fi

# ---------------------------------------------------------------- 2. Postgres role/schema + .env.example
if ! grep -q "CREATE ROLE ${ROLE} " "$SCHEMAS_FILE"; then
  sed -i "/^EOSQL$/i\\
  CREATE ROLE ${ROLE} LOGIN PASSWORD '\${${UPPER}_DB_PASSWORD}';\\
  CREATE SCHEMA ${ROLE} AUTHORIZATION ${ROLE};" "$SCHEMAS_FILE"
fi
grep -q "^${UPPER}_DB_PASSWORD=" "$ENV_FILE" || printf '%s_DB_PASSWORD=\n' "$UPPER" >> "$ENV_FILE"

# ---------------------------------------------------------------- 3. CI workflow
[ -e "$ROOT/.github/workflows/$NAME.yml" ] || write_workflow "$ROOT" "$NAME"

# ---------------------------------------------------------------- Summary
cat <<EOF
Created services/$NAME
  package     : ${BASE_PKG}.$PKG
  main class  : ${PASCAL}Application
  role/schema : ${ROLE}
  CI workflow : .github/workflows/$NAME.yml
  Release     : git tag $NAME/v0.1.0 && git push origin $NAME/v0.1.0  ->  ghcr.io/<owner>/$NAME:0.1.0

Done automatically:
  - infra/data/postgres/init/01-schemas.sh : CREATE ROLE/SCHEMA ${ROLE}
  - infra/.env.example                     : ${UPPER}_DB_PASSWORD=

Next: replace the Item/Catalog example with the real domain (paths under services/$NAME/):
  1. Domain model
     $PKG_DIR/domain/model/Item.java
       -> rename to your aggregate (e.g. Order.java), keep it plain Java (no Spring/JPA).
     $PKG_DIR/domain/model/*Exception.java
       -> replace with your domain exceptions, or delete them.
  2. Ports
     $PKG_DIR/domain/port/in/*UseCase.java
       -> one interface per use case the service exposes (e.g. PlaceOrderUseCase).
     $PKG_DIR/domain/port/out/ItemRepository.java, CatalogPort.java
       -> what the use cases need from the outside (persistence, other services, Kafka).
  3. Application
     $PKG_DIR/application/ItemService.java
       -> implement the new use cases using only the ports.
     $PKG_DIR/config/UseCaseConfig.java
       -> update the @Bean that wires the service with its ports.
  4. Adapters
     $PKG_DIR/adapter/in/web/ItemController.java       -> REST endpoints (or implement the OpenAPI-generated interface).
     $PKG_DIR/adapter/out/persistence/*                -> JPA entity, Spring Data repository, port implementation.
     $PKG_DIR/adapter/out/grpc/CatalogGrpcAdapter.java, $PKG_DIR/config/GrpcClientConfig.java
       -> delete, or replace with your gRPC clients (contracts/proto). Other services are called only through gRPC.
  5. Database
     src/main/resources/db/migration/V1__create_item_table.sql
       -> rename to V1__<your_table>.sql with your tables (schema ${ROLE} is set automatically).
  6. Configuration
     src/main/resources/application.yaml and EXPOSE in Dockerfile
       -> server.port: the next free one (table in docs/services.md). Add the service to
          infra/observability/prometheus/prometheus.yaml.
     src/main/resources/application.yaml
       -> remove "spring.grpc.client.channel.catalog" if unused; add one channel per service called.
     src/test/resources/application-local.yaml
       -> gRPC channels: in-process:<name>. Third-party APIs: WireMock (http://localhost:\${wiremock.port}).
     src/test/resources/wiremock/mappings/
       -> stubs for third-party HTTP APIs, if any (bodies go in wiremock/__files/).
     Run locally: mvn spring-boot:test-run -Dspring-boot.run.profiles=local
  7. Tests
     $TEST_DIR/application/ItemServiceTest.java -> unit tests for the new use cases (Mockito).
     $TEST_DIR/ItemFlowIT.java                  -> integration tests (Testcontainers + in-memory gRPC).
     $TEST_DIR/fake/FakeCatalogServer.java      -> one in-memory server per service called.
     $TEST_DIR/ArchitectureTest.java            -> keep as is: it enforces the hexagonal rules.

Then run: ./scripts/infra.sh start   (adds the password, the role and the schema)
          (cd services/$NAME && mvn spotless:apply verify)
EOF
