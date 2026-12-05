#!/usr/bin/env bash
# Claude Code Stop hook: before Claude finishes a turn, run the fast checks for each side of the app whose
# uncommitted changes (tracked diff + untracked files) it hasn't checked yet:
#   frontend: recipe-ui/, openapi.json                                   -> make check-frontend
#   backend:  src/, build.gradle, settings.gradle, gradle/, gradle.lockfile, lombok.config, openapi.json
#                                                                        -> make check-backend
# A failure blocks the stop and hands Claude the PASS/FAIL lines (with log tails) to fix.
# Each side's changes are fingerprinted; a fingerprint that already passed, or already failed, isn't run again,
# so a question asked mid-task costs nothing, and Claude stopping without changing anything after a failure
# ends the loop (the user gets a warning instead). A clean side is skipped.
# State: build/claude-hooks/. Off for a session: CLAUDE_STOP_CHECKS=0.
set -uo pipefail

[ "${CLAUDE_STOP_CHECKS:-1}" = "0" ] && exit 0
cat >/dev/null # hook input: not needed, the fingerprints carry the state

root="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$root" || exit 0
state="$root/build/claude-hooks"
mkdir -p "$state"

frontend_paths=(recipe-ui openapi.json)
backend_paths=(src build.gradle settings.gradle gradle gradle.lockfile lombok.config openapi.json)

# Fingerprint of a side's uncommitted changes; empty when there are none.
fingerprint() {
  local changes
  changes=$(
    git diff HEAD --binary -- "$@"
    git ls-files -z --others --exclude-standard -- "$@" | while IFS= read -r -d '' f; do
      echo "$f $(git hash-object -- "$f")"
    done
  )
  [ -n "$changes" ] && printf '%s' "$changes" | shasum | cut -c1-40
}

failures=""
warnings=""
for side in frontend backend; do
  if [ "$side" = frontend ]; then fp=$(fingerprint "${frontend_paths[@]}"); else fp=$(fingerprint "${backend_paths[@]}"); fi
  [ -n "$fp" ] || continue
  [ "$fp" = "$(cat "$state/$side.passed" 2>/dev/null)" ] && continue
  if [ "$fp" = "$(cat "$state/$side.failed" 2>/dev/null)" ]; then
    warnings+="make check-$side still fails (no change since the last run; logs in build/logs/). "
    continue
  fi
  out=$(scripts/harness/with-node.sh make --no-print-directory "check-$side" 2>&1)
  status=$?
  out=$(printf '%s\n' "$out" | sed $'s/\x1b\\[[0-9;]*m//g')
  if [ $status -eq 0 ]; then
    echo "$fp" > "$state/$side.passed"; rm -f "$state/$side.failed"
  else
    echo "$fp" > "$state/$side.failed"
    failures+="make check-$side failed:"$'\n'"$(printf '%s\n' "$out" | awk '/^  FAIL /{print; next} /^  ---- last/{p=1} p{print} /^  ----$/{p=0}')"$'\n\n'
  fi
done

if [ -n "$failures" ]; then
  jq -n --arg r "Stop hook (.claude/hooks/stop-checks.sh): fix these before finishing; full logs in build/logs/.
$failures" '{decision: "block", reason: $r}'
elif [ -n "$warnings" ]; then
  jq -n --arg m "$warnings" '{systemMessage: $m}'
fi
exit 0
