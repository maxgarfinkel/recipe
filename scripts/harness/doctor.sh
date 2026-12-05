#!/usr/bin/env bash
# Check the local toolchain and git hooks. Exits non-zero if anything `make check` needs is missing.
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

# Node: Vite 7 needs ^20.19 or >=22.12; dependency-cruiser ^20.12, ^22 or >=24
if command -v node >/dev/null 2>&1; then
  nv=$(node -v | sed 's/^v//')
  major=${nv%%.*}; rest=${nv#*.}; minor=${rest%%.*}
  if scripts/harness/with-node.sh --check; then
    ok "Node $nv"
  else
    bad "Node ^20.19, ^22.12 or >=24 required (found $nv; dependency-cruiser refuses 23). .nvmrc: $(cat .nvmrc)"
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

# jq: the Claude Code hooks (.claude/hooks/) read their input with it
if command -v jq >/dev/null 2>&1; then
  ok "jq $(jq --version | sed 's/^jq-//')"
else
  warn "jq not found: the Claude Code hooks in .claude/hooks/ need it (macOS 15+ ships it; else brew install jq)"
fi

# Docker daemon
if ! command -v docker >/dev/null 2>&1; then
  warn "docker not installed: make test and the app need it (make check is unaffected)"
elif docker info >/dev/null 2>&1; then
  ok "Docker daemon running"
else
  warn "Docker daemon not running: make test and the app need it (make check is unaffected)"
fi

# Git hooks (lefthook.yml). A hook whose lefthook binary is gone skips silently, so check both.
hooks_dir=$(git rev-parse --git-path hooks 2>/dev/null)
lefthook_bin=$(scripts/harness/tools.sh path lefthook 2>/dev/null) || lefthook_bin=
if ! grep -q lefthook "$hooks_dir/pre-commit" 2>/dev/null || ! grep -q lefthook "$hooks_dir/pre-push" 2>/dev/null; then
  warn "git hooks not installed: run make hooks (gitleaks + format + lint on commit, make check on push)"
elif [ -z "$lefthook_bin" ] || ! grep -qF "$lefthook_bin" "$hooks_dir/pre-commit"; then
  warn "git hooks' lefthook binary is missing or another version: run make hooks again"
else
  ok "git hooks installed (lefthook)"
fi

if [ $fail -ne 0 ]; then
  echo "doctor: problems found"
else
  echo "doctor: ready for make check"
fi
exit $fail
