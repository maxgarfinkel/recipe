#!/usr/bin/env bash
# Check the local toolchain. Exits non-zero if anything `make check` needs is missing.
# Docker is only a warning: `make check` doesn't use it, but DB-backed tests and the app do.
set -uo pipefail
cd "$(dirname "$0")/../.."

fail=0
ok()   { printf '  \033[32mOK\033[0m    %s\n' "$1"; }
warn() { printf '  \033[33mWARN\033[0m  %s\n' "$1"; }
bad()  { printf '  \033[31mFAIL\033[0m  %s\n' "$1"; fail=1; }

# Java 21 (build.gradle toolchain)
if command -v java >/dev/null 2>&1; then
  jv=$(java -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+).*/\1/')
  if [ "$jv" = "21" ]; then ok "Java $jv"; else bad "Java 21 required (found $jv on PATH)"; fi
else
  bad "java not found on PATH (Java 21 required)"
fi

# Node: Vite 7 needs ^20.19 or >=22.12
if command -v node >/dev/null 2>&1; then
  nv=$(node -v | sed 's/^v//')
  major=${nv%%.*}; rest=${nv#*.}; minor=${rest%%.*}
  if { [ "$major" -eq 20 ] && [ "$minor" -ge 19 ]; } || { [ "$major" -eq 22 ] && [ "$minor" -ge 12 ]; } || [ "$major" -ge 23 ]; then
    ok "Node $nv"
  else
    bad "Node ^20.19 or >=22.12 required (found $nv)"
  fi
else
  bad "node not found on PATH"
fi

if command -v npm >/dev/null 2>&1; then ok "npm $(npm -v)"; else bad "npm not found on PATH"; fi

if [ -d recipe-ui/node_modules ]; then
  ok "recipe-ui/node_modules present"
else
  warn "recipe-ui/node_modules missing (make check will run npm ci)"
fi

# Docker daemon
if ! command -v docker >/dev/null 2>&1; then
  warn "docker not installed: DB-backed tests and the app can't run (make check is unaffected)"
elif docker info >/dev/null 2>&1; then
  ok "Docker daemon running"
else
  warn "Docker daemon not running: DB-backed tests and the app can't run (make check is unaffected)"
fi

if [ $fail -ne 0 ]; then
  echo "doctor: problems found"
else
  echo "doctor: ready for make check"
fi
exit $fail
