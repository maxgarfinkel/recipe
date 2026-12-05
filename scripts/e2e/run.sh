#!/usr/bin/env bash
# End-to-end tests: starts a throwaway stack, runs the Playwright suite in e2e/ against it, and always tears it down.
#
# The stack is separate from `make up`, so both can run at once and the dev database is never touched:
#   Postgres  a fresh container on localhost:15432 (data in tmpfs, removed afterwards), seeded from scripts/dev/seed.sql
#   backend   the bootJar on :18080, `e2e` profile (dev login bypass, Anthropic stub)
#   UI        a `vite build --mode e2e` bundle (VITE_AUTH_MODE=dev) served by `vite preview` on :14173, /api → :18080
#
# Usage: scripts/e2e/run.sh [playwright args...]     e.g. scripts/e2e/run.sh tests/import.spec.ts
# Logs: .run/e2e/*.log. Playwright report and failure traces/screenshots: build/e2e/.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

RUN="$ROOT/.run/e2e"
OUT="$ROOT/build/e2e"
DB_PORT=15432
BACKEND_PORT=18080
UI_PORT=14173
BACKEND_URL="http://localhost:$BACKEND_PORT"
UI_URL="http://localhost:$UI_PORT"
DB_CONTAINER="recipes-e2e-postgres"
DB_NAME=recipes_e2e
DB_USER=e2e
DB_PASSWORD=e2e
# The same image as the dev database (compose.yaml).
DB_IMAGE=$(sed -n "s/^ *image: *['\"]\{0,1\}\(postgres[^'\"]*\)['\"]\{0,1\}$/\1/p" compose.yaml | head -1)

mkdir -p "$RUN" "$OUT"

ok()   { printf '  \033[32mOK\033[0m    %s\n' "$1"; }
bad()  { printf '  \033[31mFAIL\033[0m  %s\n' "$1"; }
die()  { bad "$1"; exit 1; }
show_log() { echo "  Last 30 lines of $1:"; tail -n 30 "$1" | sed 's/^/  | /'; }

BACKEND_PID=""
UI_PID=""

teardown() {
  [ -n "$UI_PID" ] && kill "$UI_PID" 2>/dev/null
  if [ -n "$BACKEND_PID" ]; then
    kill "$BACKEND_PID" 2>/dev/null
    for _ in $(seq 1 30); do kill -0 "$BACKEND_PID" 2>/dev/null || break; sleep 0.5; done
    kill -9 "$BACKEND_PID" 2>/dev/null
  fi
  docker rm -f "$DB_CONTAINER" >/dev/null 2>&1
  ok "e2e stack stopped"
}
trap teardown EXIT
trap 'exit 130' INT TERM

require_port_free() {
  local owner
  owner=$(lsof -nP -iTCP:"$1" -sTCP:LISTEN -t 2>/dev/null | head -1)
  [ -z "$owner" ] || die "Port $1 is in use by pid $owner ($(ps -p "$owner" -o command= | cut -c1-80)). Is another make e2e running?"
}

wait_for() { # name url timeout pid log
  local name=$1 url=$2 timeout=$3 pid=$4 log=$5 start=$SECONDS
  until curl -fs -o /dev/null "$url"; do
    kill -0 "$pid" 2>/dev/null || { bad "$name exited during startup"; show_log "$log"; return 1; }
    (( SECONDS - start < timeout )) || { bad "$name not ready at $url after ${timeout}s"; show_log "$log"; return 1; }
    sleep 1
  done
  ok "$name ready on $url ($(( SECONDS - start ))s)"
}

docker info >/dev/null 2>&1 || die "Docker daemon not running: start Docker (e.g. open -a Docker) and retry."
[ -n "$DB_IMAGE" ] || die "Couldn't read the Postgres image from compose.yaml."
docker rm -f "$DB_CONTAINER" >/dev/null 2>&1   # left over from a run that was killed
for port in $DB_PORT $BACKEND_PORT $UI_PORT; do require_port_free "$port"; done

start=$SECONDS

# ---- tools: e2e dependencies and the Chromium build Playwright needs (no-ops when present) ----
if [ ! -f e2e/node_modules/.package-lock.json ] || [ e2e/package-lock.json -nt e2e/node_modules/.package-lock.json ]; then
  npm --prefix e2e ci >"$RUN/install.log" 2>&1 || { bad "npm ci in e2e/ failed"; show_log "$RUN/install.log"; exit 1; }
fi
(cd e2e && npx playwright install chromium) >"$RUN/browser-install.log" 2>&1 \
  || { bad "Playwright browser install failed"; show_log "$RUN/browser-install.log"; exit 1; }
(cd e2e && npx tsc --noEmit) >"$RUN/typecheck.log" 2>&1 \
  || { bad "e2e type check failed"; show_log "$RUN/typecheck.log"; exit 1; }
ok "Playwright and Chromium ready; e2e sources type-check"

# ---- Postgres: a fresh, empty database every run ----
docker run -d --rm --name "$DB_CONTAINER" -p "127.0.0.1:$DB_PORT:5432" --tmpfs /var/lib/postgresql/data \
  -e POSTGRES_DB="$DB_NAME" -e POSTGRES_USER="$DB_USER" -e POSTGRES_PASSWORD="$DB_PASSWORD" \
  "$DB_IMAGE" >"$RUN/postgres.log" 2>&1 || { bad "Postgres container didn't start"; show_log "$RUN/postgres.log"; exit 1; }
for _ in $(seq 1 60); do
  # pg_isready over TCP: the image's init phase only listens on the socket, so this waits for the real server.
  docker exec "$DB_CONTAINER" pg_isready -h 127.0.0.1 -U "$DB_USER" -d "$DB_NAME" >/dev/null 2>&1 && break
  sleep 1
done
docker exec "$DB_CONTAINER" pg_isready -h 127.0.0.1 -U "$DB_USER" -d "$DB_NAME" >/dev/null 2>&1 \
  || die "Postgres not ready after 60s (docker logs $DB_CONTAINER)"
ok "Postgres ($DB_IMAGE) on localhost:$DB_PORT"

# ---- backend: build in parallel with the UI bundle ----
./gradlew --console=plain -q bootJar >"$RUN/backend-build.log" 2>&1 &
build_pid=$!
(cd recipe-ui && VITE_AUTH_MODE=dev node node_modules/vite/bin/vite.js build --mode e2e \
    --outDir "$OUT/ui" --emptyOutDir) >"$RUN/ui-build.log" 2>&1 \
  || { wait $build_pid; bad "UI build failed"; show_log "$RUN/ui-build.log"; exit 1; }
wait $build_pid || { bad "backend build failed"; show_log "$RUN/backend-build.log"; exit 1; }
ok "backend jar and e2e UI bundle built"

jar=$(ls build/libs/recipes-*.jar 2>/dev/null | grep -v -- '-plain\.jar$' | head -1)
[ -n "$jar" ] || die "no jar in build/libs after bootJar"
# The env is set explicitly so DB_* or ANTHROPIC_* exported in the shell can't point the tests elsewhere.
(export SPRING_PROFILES_ACTIVE=e2e SERVER_PORT=$BACKEND_PORT ANTHROPIC_MODE=stub \
    DB_URL="jdbc:postgresql://localhost:$DB_PORT/$DB_NAME" DB_USERNAME="$DB_USER" DB_PASSWORD="$DB_PASSWORD"; \
  exec java -jar "$jar" >"$RUN/backend.log" 2>&1) &
BACKEND_PID=$!
wait_for backend "$BACKEND_URL/actuator/health" 120 "$BACKEND_PID" "$RUN/backend.log" || exit 1

# Flyway has created the schema: load the seed data.
docker exec -i "$DB_CONTAINER" psql -v ON_ERROR_STOP=1 -q -U "$DB_USER" -d "$DB_NAME" --single-transaction -f - \
  <scripts/dev/seed.sql >"$RUN/seed.log" 2>&1 || { bad "seeding failed"; show_log "$RUN/seed.log"; exit 1; }
ok "seeded from scripts/dev/seed.sql"

# ---- UI: the built bundle, /api proxied to the e2e backend ----
(cd recipe-ui && export API_PROXY_TARGET="$BACKEND_URL" \
  && exec node node_modules/vite/bin/vite.js preview --mode e2e --outDir "$OUT/ui" --port "$UI_PORT" --strictPort) \
  >"$RUN/ui.log" 2>&1 &
UI_PID=$!
wait_for UI "$UI_URL" 30 "$UI_PID" "$RUN/ui.log" || exit 1
echo "  stack ready in $(( SECONDS - start ))s"

# ---- the suite ----
(cd e2e && E2E_BASE_URL="$UI_URL" npx playwright test "$@")
status=$?
if [ $status -eq 0 ]; then
  ok "Playwright suite passed"
else
  bad "Playwright suite failed: report build/e2e/report/index.html (npx --prefix e2e playwright show-report build/e2e/report);"
  echo "        traces and screenshots of failed tests in build/e2e/results/; stack logs in .run/e2e/"
fi
exit $status
