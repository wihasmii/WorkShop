#!/usr/bin/env bash
# Pre-commit hook: compile + test (see agent_docs/testing.md).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [[ -z "${JAVA_HOME:-}" ]]; then
  for candidate in "$ROOT/.jdks"/*/; do
    if [[ -x "${candidate}bin/java" ]]; then
      export JAVA_HOME="${candidate%/}"
      break
    fi
  done
fi

MVN="$ROOT/mvnw"
if [[ ! -x "$MVN" ]]; then
  echo "Missing mvnw at $MVN" >&2
  exit 1
fi

echo "pre-commit: mvn compile..." >&2
"$MVN" -q compile

echo "pre-commit: mvn test..." >&2
"$MVN" -q test
