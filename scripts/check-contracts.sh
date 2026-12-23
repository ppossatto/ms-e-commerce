#!/usr/bin/env bash
# Rejects changes in contracts/ that break the consumers of the REST and gRPC APIs (ADR 0014).
# Avro events are checked by scripts/avro-registry.py instead.
#
# Usage (from the repository root): ./scripts/check-contracts.sh [base-ref]   (default: origin/main)
#
#   contracts/proto   : buf lint + buf breaking against base-ref
#   contracts/openapi : oasdiff breaking against base-ref, one file at a time
#
# Exit codes: 0 ok, 1 a contract is invalid, breaking or was deleted.
#
# Requirements: git and Docker. Set BUF or OASDIFF to use a local binary instead of the image.
set -euo pipefail

BUF_IMAGE="bufbuild/buf:1.76.0"
OASDIFF_IMAGE="tufin/oasdiff:v1.35.0"

BASE_REF="${1:-origin/main}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
HEAD_DIR="$ROOT/contracts"

git -C "$ROOT" rev-parse --verify --quiet "${BASE_REF}^{commit}" > /dev/null || { echo "Unknown ref: $BASE_REF" >&2; exit 1; }

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
chmod 755 "$TMP" # the images may not run as root
git -C "$ROOT" archive "$BASE_REF" contracts | tar -x -C "$TMP"
BASE_DIR="$TMP/contracts"

# Both folders are mounted at their own path, so paths are the same inside and outside the container.
run() {
  local binary="$1" image="$2"
  shift 2
  if [ -n "$binary" ]; then
    "$binary" "$@"
  else
    docker run --rm -v "$HEAD_DIR:$HEAD_DIR:ro" -v "$BASE_DIR:$BASE_DIR:ro" "$image" "$@"
  fi
}
buf() { run "${BUF:-}" "$BUF_IMAGE" "$@"; }
oasdiff() { run "${OASDIFF:-}" "$OASDIFF_IMAGE" "$@"; }
has_files() { [ -d "$1" ] && [ -n "$(find "$1" -name "$2" -print -quit)" ]; }

FAILED=false
fail() { echo "FAILED: $1" >&2; FAILED=true; }

echo "== gRPC (contracts/proto) against $BASE_REF"
if has_files "$HEAD_DIR/proto" '*.proto'; then
  buf lint "$HEAD_DIR/proto" || fail "buf lint"
fi
if ! has_files "$BASE_DIR/proto" '*.proto'; then
  echo "no .proto files in $BASE_REF: nothing to compare"
elif ! has_files "$HEAD_DIR/proto" '*.proto'; then
  fail "every .proto file was deleted"
else
  # The rules of this branch are used, so a change in buf.yaml is visible in the same review.
  buf breaking "$HEAD_DIR/proto" --against "$BASE_DIR/proto" --config "$HEAD_DIR/proto/buf.yaml" || fail "buf breaking"
fi

echo "== REST (contracts/openapi) against $BASE_REF"
if ! has_files "$BASE_DIR/openapi" '*.yaml'; then
  echo "no OpenAPI files in $BASE_REF: nothing to compare"
else
  while IFS= read -r base; do
    name="${base#"$BASE_DIR"/}"
    if [ ! -f "$HEAD_DIR/$name" ]; then
      fail "contracts/$name was deleted"
    else
      echo "contracts/$name"
      oasdiff breaking "$base" "$HEAD_DIR/$name" --fail-on ERR || fail "contracts/$name has breaking changes"
    fi
  done < <(find "$BASE_DIR/openapi" -name '*.yaml' | sort)
fi

if $FAILED; then
  echo "A breaking change needs a new version (v2) next to the current one. See docs/adr/0014-contract-testing.md" >&2
  exit 1
fi
echo "Contracts ok"
