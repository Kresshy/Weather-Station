#!/usr/bin/env bash
# Stop hook: when the Android project has uncommitted changes, run formatting and
# unit tests before Claude finishes. Exit 2 sends the failure back to Claude.
set -u

input=$(cat)
# Already continuing because of this hook: let Claude stop to avoid a loop.
if [ "$(printf '%s' "$input" | jq -r '.stop_hook_active // false')" = "true" ]; then
  exit 0
fi

root=$(git rev-parse --show-toplevel 2>/dev/null) || exit 0
if [ -z "$(git -C "$root" status --porcelain -- weatherstation)" ]; then
  exit 0
fi

cd "$root/weatherstation" || exit 0
log=$(mktemp)
if ./gradlew spotlessApply test -q >"$log" 2>&1; then
  rm -f "$log"
  exit 0
fi

{
  echo "Android verification failed (./gradlew spotlessApply test). Fix before finishing:"
  grep -v 'WARNING\|warning\|Example of\|^[0-9]* warnings$' "$log" | grep -v '^\s*$' | tail -30
  failed=$(grep -l '<failure' app/build/test-results/testDebugUnitTest/*.xml 2>/dev/null)
  if [ -n "$failed" ]; then
    echo "Failing tests:"
    grep -h -B1 '<failure' $failed | grep -o 'testcase name="[^"]*" classname="[^"]*"\|failure message="[^"]*"' | head -20
  fi
} >&2
rm -f "$log"
exit 2
