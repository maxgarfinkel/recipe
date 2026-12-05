#!/usr/bin/env bash
# Print how many architecture violations are baselined, per rule, under a `make check` step line.
#   backend:  the ArchUnit frozen store (src/test/resources/archunit_store), cleared by V4
#   frontend: dependency-cruiser has no baseline
#
# Usage: scripts/harness/arch-baseline.sh backend|frontend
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
  *)
    echo "usage: $0 backend|frontend" >&2
    exit 2
    ;;
esac
