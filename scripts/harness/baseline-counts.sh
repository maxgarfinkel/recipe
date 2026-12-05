#!/usr/bin/env bash
# Print how many violations a check has baselined, per rule, under its `make check` step line.
#   backend:  the ArchUnit frozen store (src/test/resources/archunit_store), cleared by V4
#   frontend: dependency-cruiser has no baseline
#   eslint:   ESLint bulk suppressions (recipe-ui/eslint-suppressions.json), cleared by V1
#   knip:     knip findings (recipe-ui/knip-baseline.json), cleared by V2
#
# Usage: scripts/harness/baseline-counts.sh backend|frontend|eslint|knip
set -uo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"

case "${1:-}" in
  backend)
    store="$root/src/test/resources/archunit_store"
    if [ ! -f "$store/stored.rules" ]; then
      echo "        frozen: none (no store; every rule is a hard gate)"
      exit 0
    fi
    total=0
    lines=()
    # stored.rules is a Java properties file: "<rule description, spaces escaped>=<violations file>".
    while IFS= read -r entry; do
      case "$entry" in ''|'#'*) continue ;; esac
      file="${entry##*=}"
      rule="${entry%=*}"
      rule="$(printf '%s' "$rule" | sed 's/\\\(.\)/\1/g')"
      # One violation per line; a violation that spans lines continues them with a trailing backslash.
      count=0
      [ -s "$store/$file" ] && count=$(grep -c -v '\\$' "$store/$file")
      total=$((total + count))
      lines+=("$(printf '        %4d  %s' "$count" "$rule")")
    done < "$store/stored.rules"
    echo "        frozen: $total ArchUnit violation(s) in src/test/resources/archunit_store (V4)"
    printf '%s\n' "${lines[@]}"
    ;;
  frontend)
    # dependency-cruiser had no violations when H7 added it, so it has no baseline.
    echo "        baselined: none (every dependency-cruiser rule is a hard gate)"
    ;;
  eslint)
    # { "<file>": { "<rule>": { "count": n } } } -> total and count per rule, most first.
    node -e '
      const s = require(process.argv[1]); const per = {}; let total = 0;
      for (const rules of Object.values(s)) for (const [rule, { count }] of Object.entries(rules)) {
        per[rule] = (per[rule] ?? 0) + count; total += count;
      }
      console.log(`        suppressed: ${total} ESLint hit(s) in recipe-ui/eslint-suppressions.json (V1)`);
      for (const [rule, n] of Object.entries(per).sort((a, b) => b[1] - a[1]))
        console.log(`        ${String(n).padStart(4)}  ${rule}`);
    ' "$root/recipe-ui/eslint-suppressions.json"
    ;;
  knip)
    # [ "<type>\t<file>\t<name>", ... ] -> total and count per issue type.
    node -e '
      const b = require(process.argv[1]); const per = {};
      for (const key of b) { const type = key.split("\t")[0]; per[type] = (per[type] ?? 0) + 1; }
      console.log(`        baselined: ${b.length} knip finding(s) in recipe-ui/knip-baseline.json (V2)`);
      for (const [type, n] of Object.entries(per).sort((a, b) => b[1] - a[1]))
        console.log(`        ${String(n).padStart(4)}  ${type}`);
    ' "$root/recipe-ui/knip-baseline.json"
    ;;
  *)
    echo "usage: $0 backend|frontend|eslint|knip" >&2
    exit 2
    ;;
esac
