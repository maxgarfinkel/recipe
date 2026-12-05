#!/usr/bin/env bash
# Starts the Playwright MCP server (pinned in e2e/package-lock.json) for interactive browser checks; .mcp.json runs
# this. Headless Chromium with an in-memory profile; screenshots and other files go to build/playwright-mcp/.
# Point it at the app from `make up` (http://localhost:5173, signed in as Dev User).
#
# stdout is the MCP protocol stream: everything else goes to stderr.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$ROOT/build/playwright-mcp"
cd "$ROOT/e2e"

if [ ! -f node_modules/.package-lock.json ] || [ package-lock.json -nt node_modules/.package-lock.json ]; then
  npm ci --no-audit --no-fund >&2
fi
# The Chromium build of the MCP's own Playwright; a no-op when it's already installed.
node node_modules/playwright-core/cli.js install chromium >&2

# Run from the output directory: a screenshot saved under a relative file name lands there too.
mkdir -p "$OUT"
cd "$OUT"
exec node "$ROOT/e2e/node_modules/@playwright/mcp/cli.js" \
  --headless --browser chromium --isolated \
  --viewport-size 1280x800 \
  --output-dir "$OUT" \
  "$@"
