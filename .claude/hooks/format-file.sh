#!/usr/bin/env bash
# Claude Code PostToolUse hook (Edit|Write|MultiEdit): format the file Claude just changed, the way
# `make format` would: Prettier for recipe-ui/ files, Spotless (palantir-java-format) for src/**/*.java.
# Anything else is left alone. Never blocks: a file that doesn't parse yet stays as written, and the Stop
# hook (stop-checks.sh) reports it if it's still broken when Claude finishes.
set -uo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
file=$(jq -r '.tool_input.file_path // empty')
[ -n "$file" ] && [ -f "$file" ] || exit 0
case "$file" in /*) ;; *) file="$root/$file" ;; esac
rel="${file#"$root"/}"

case "$rel" in
  recipe-ui/*)
    # .prettierignore (generated, lockfiles, package.json) is read from recipe-ui/; --ignore-unknown skips
    # file types Prettier doesn't handle.
    cd "$root/recipe-ui" && "$root/scripts/harness/with-node.sh" \
      npx --no-install prettier --write --ignore-unknown --log-level warn "${rel#recipe-ui/}" >/dev/null 2>&1
    ;;
  src/*.java)
    # spotlessIdeHook formats only this file (same rules as spotlessApply); ~1 s with a warm Gradle daemon.
    cd "$root" && ./gradlew --console=plain --quiet spotlessApply -PspotlessIdeHook="$file" >/dev/null 2>&1
    ;;
esac
exit 0
