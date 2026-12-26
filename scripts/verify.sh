#!/usr/bin/env bash
# Single canonical verification script for humans and AI coding agents.
# Usage:
#   ./scripts/verify.sh             # Run both Arduino firmware tests and Android verification
#   ./scripts/verify.sh --firmware  # Run Arduino C++ host unit tests only
#   ./scripts/verify.sh --android   # Run Android spotlessApply + test + build only
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODE="${1:---all}"

run_firmware() {
  echo "==> Running Arduino firmware C++ host tests..."
  local bin
  bin="$(mktemp)"
  trap 'rm -f "$bin"' RETURN
  g++ -std=c++17 -Wall -Wextra -Werror \
    -I"$ROOT/arduino/tests/mocks" \
    "$ROOT/arduino/tests/weatherstation_test.cpp" \
    -o "$bin"
  "$bin"
}

run_android() {
  echo "==> Running Android spotlessApply, tests, and build..."
  (cd "$ROOT/weatherstation" && ./gradlew spotlessApply test build)
}

case "$MODE" in
  --firmware)
    run_firmware
    ;;
  --android)
    run_android
    ;;
  --all)
    run_firmware
    run_android
    ;;
  *)
    echo "Usage: $0 [--all|--firmware|--android]" >&2
    exit 1
    ;;
esac
