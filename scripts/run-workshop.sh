#!/usr/bin/env bash
# Run WorkShop from a Maven package build (module-path launcher).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# Unpacked dist zip: run-workshop.sh and lib/ sit together; dev clone: scripts/ + target/dist/lib
if [[ -d "$SCRIPT_DIR/lib" ]]; then
  ROOT="$SCRIPT_DIR"
else
  ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
fi

cd "$ROOT"
MVN="${ROOT}/mvnw"
LIB_DIR="${WORKSHOP_LIB_DIR:-$ROOT/target/dist/lib}"
ICAL4J_JAR="${WORKSHOP_ICAL4J_JAR:-$ROOT/lib/ical4j.core-3.2.15.jar}"

if [[ ! -x "$MVN" ]]; then
  echo "Missing mvnw at $MVN" >&2
  exit 1
fi

if [[ ! -d "$LIB_DIR" ]] || [[ -z "$(find "$LIB_DIR" -maxdepth 1 -name 'workshop-*.jar' 2>/dev/null | head -1)" ]]; then
  echo "Building WorkShop distribution (mvn package)..." >&2
  "$MVN" -q package -DskipTests
fi

if [[ ! -f "$ICAL4J_JAR" ]]; then
  echo "Missing ical4j JAR at $ICAL4J_JAR" >&2
  exit 1
fi

MODULE_PATH="$ICAL4J_JAR"
while IFS= read -r -d '' jar; do
  MODULE_PATH="${MODULE_PATH}:${jar}"
done < <(find "$LIB_DIR" -maxdepth 1 -name '*.jar' -print0)

JAVA_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if [[ -z "${JAVA_HOME:-}" ]] || [[ ! -x "$JAVA_BIN" ]]; then
  JAVA_BIN="java"
fi

exec "$JAVA_BIN" \
  --module-path "$MODULE_PATH" \
  -m com.workshop/com.workshop.Main \
  "$@"
