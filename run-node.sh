#!/usr/bin/env bash
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

# Build classpath from target/classes and local Maven repo
CP="target/classes:$(find ~/.m2/repository/com/fasterxml/jackson ~/.m2/repository/org/bitlet -name "*.jar" 2>/dev/null | tr '\n' ':')"

exec java -cp "$CP" Main "$@"
