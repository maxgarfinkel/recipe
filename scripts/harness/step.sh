#!/usr/bin/env bash
# Run one check step: full output goes to build/logs/<name>.log,
# the terminal gets a one-line result (plus the log tail on failure).
#
# Usage: scripts/harness/step.sh <name> <command...>
set -uo pipefail

name="$1"; shift
root="$(cd "$(dirname "$0")/../.." && pwd)"
log_dir="$root/build/logs"
log="$log_dir/$name.log"
mkdir -p "$log_dir"

start=$(date +%s)
{
  echo "\$ $*"
  echo "# started $(date -u +%Y-%m-%dT%H:%M:%SZ) in $(pwd)"
  echo
} > "$log"
"$@" >> "$log" 2>&1
status=$?
secs=$(( $(date +%s) - start ))

if [ $status -eq 0 ]; then
  printf '  \033[32mPASS\033[0m  %-20s %4ss   build/logs/%s.log\n' "$name" "$secs" "$name"
else
  printf '  \033[31mFAIL\033[0m  %-20s %4ss   build/logs/%s.log\n' "$name" "$secs" "$name"
  echo "  ---- last 30 lines of build/logs/$name.log ----"
  tail -n 30 "$log" | sed 's/^/  | /'
  echo "  ----"
fi
exit $status
