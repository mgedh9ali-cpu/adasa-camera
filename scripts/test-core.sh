#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
javac --release 17 -d "$tmp" $(find core/src -name '*.java')
java -cp "$tmp" com.adasa.core.CoreChecks
