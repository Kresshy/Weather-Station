#!/usr/bin/env bash
# Stop hook: when Arduino or Android files have uncommitted changes, run
# verification before the agent finishes. Exit 2 sends failures back to the agent.
set -u

input=$(cat)
# Already continuing because of this hook: let the agent stop to avoid a loop.
if command -v jq >/dev/null 2>&1; then
  if [ "$(printf '%s' "$input" | jq -r '.stop_hook_active // false' 2>/dev/null)" = "true" ]; then
    exit 0
  fi
elif printf '%s' "$input" | grep -Eq '"stop_hook_active"[[:space:]]*:[[:space:]]*true'; then
  exit 0
fi

root=$(git rev-parse --show-toplevel 2>/dev/null) || exit 0
has_arduino=$(git -C "$root" status --porcelain -- arduino)
has_android=$(git -C "$root" status --porcelain -- weatherstation)

if [ -n "$has_arduino" ]; then
  log=$(mktemp)
  if ! "$root/scripts/verify.sh" --firmware >"$log" 2>&1; then
    {
      echo "Arduino firmware verification failed (./scripts/verify.sh --firmware). Fix before finishing:"
      tail -30 "$log"
    } >&2
    rm -f "$log"
    exit 2
  fi
  rm -f "$log"
fi

if [ -n "$has_android" ]; then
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
fi

exit 0
