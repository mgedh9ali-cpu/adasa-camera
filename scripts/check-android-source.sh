#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
javac --release 17 -cp "$ANDROID_HOME/platforms/android-36/android.jar" -d "$tmp" $(find app/src/main/java app/src/androidTest/java core/src/main/java -name '*.java')
