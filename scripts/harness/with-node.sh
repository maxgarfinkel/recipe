#!/usr/bin/env bash
# Run a command with a Node version the frontend tooling supports: ^20.19 || ^22.12 || >=24
# (Vite 7 needs ^20.19 || >=22.12; dependency-cruiser refuses odd-numbered releases such as 23).
# If the node on PATH doesn't qualify, use the newest version nvm has installed for the .nvmrc major version.
# Git hooks use this: a commit or push from an IDE often gets a different PATH than a terminal.
#
# Usage: scripts/harness/with-node.sh <command...>     scripts/harness/with-node.sh --check (exit 0 if supported)
set -uo pipefail
nvmrc="$(cd "$(dirname "$0")/../.." && pwd)/.nvmrc"   # runs in the caller's directory: commands get relative paths

supported() {
  local v major rest minor
  v=$(node -v 2>/dev/null) || return 1
  v=${v#v}; major=${v%%.*}; rest=${v#*.}; minor=${rest%%.*}
  { [ "$major" -eq 20 ] && [ "$minor" -ge 19 ]; } || { [ "$major" -eq 22 ] && [ "$minor" -ge 12 ]; } || [ "$major" -ge 24 ]
}

if [ "${1:-}" = "--check" ]; then supported; exit; fi

if ! supported; then
  found=$(node -v 2>/dev/null || echo "no node")
  # The newest node nvm has installed for the .nvmrc major version (no need to load nvm itself).
  want=$(tr -d ' v\n' < "$nvmrc")
  pick=$(for d in "${NVM_DIR:-$HOME/.nvm}/versions/node/v$want".*; do
    [ -d "$d" ] || continue; v=${d##*/v}; rest=${v#*.}; echo "${rest%%.*} ${rest#*.} $d"
  done | sort -k1,1n -k2,2n | tail -1 | cut -d' ' -f3-)
  [ -n "$pick" ] && [ -x "$pick/bin/node" ] && PATH="$pick/bin:$PATH" && export PATH
  if ! supported; then
    echo "with-node.sh: Node $found on PATH is not supported (need ^20.19, ^22.12 or >=24; .nvmrc says $(cat "$nvmrc"))." >&2
    echo "  Install it (nvm install $(cat "$nvmrc")) or put a supported node first on PATH, then retry." >&2
    exit 1
  fi
  echo "with-node.sh: Node $found on PATH is not supported; using $(node -v) from nvm (.nvmrc)" >&2
fi
exec "$@"
