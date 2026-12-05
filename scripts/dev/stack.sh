#!/usr/bin/env bash
# Local stack lifecycle: Postgres (compose.yaml), backend (dev profile: dev login, Anthropic stub) and the Vite dev
# server (VITE_AUTH_MODE=dev). Backend and frontend run in the background; pid and log files are in .run/.
#
# Usage: scripts/dev/stack.sh up|down|status|logs|seed|reset-db
#   LINES=<n> SERVICE=backend|frontend|postgres   for logs
#   ANTHROPIC_MODE=real ANTHROPIC_API_KEY=...       for up / reset-db, to use the real Anthropic API instead of the stub
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

RUN="$ROOT/.run"
BACKEND_PORT=8080
FRONTEND_PORT=5173
BACKEND_URL="http://localhost:$BACKEND_PORT"
FRONTEND_URL="http://localhost:$FRONTEND_PORT"
HEALTH_URL="$BACKEND_URL/actuator/health"
BACKEND_TIMEOUT=120
FRONTEND_TIMEOUT=60
# Must match compose.yaml.
DB_USER=myuser
DB_PASSWORD=secret
DB_NAME=mydatabase
SEED="$ROOT/scripts/dev/seed.sql"

mkdir -p "$RUN"

ok()   { printf '  \033[32mOK\033[0m    %s\n' "$1"; }
warn() { printf '  \033[33mWARN\033[0m  %s\n' "$1"; }
bad()  { printf '  \033[31mFAIL\033[0m  %s\n' "$1"; }
die()  { bad "$1"; exit 1; }

compose() { docker compose -f "$ROOT/compose.yaml" "$@"; }
psql_db() { compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U "$DB_USER" -d "$DB_NAME" "$@"; }

require_docker() {
  docker info >/dev/null 2>&1 || die "Docker daemon not running: start Docker (e.g. open -a Docker) and retry."
}

# ---- processes ----------------------------------------------------------------------------------------------

# pid of a running service we started, or nothing. A pid file whose process is gone or isn't ours is removed.
service_pid() {
  local name=$1 pattern=$2 file="$RUN/$1.pid" pid
  [ -f "$file" ] || return 0
  pid=$(cat "$file")
  if [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null && ps -p "$pid" -o command= | grep -q -- "$pattern"; then
    echo "$pid"
  else
    rm -f "$file"
  fi
}
backend_pid()  { service_pid backend  'recipes-.*\.jar'; }
frontend_pid() { service_pid frontend 'vite/bin/vite.js'; }

port_owner() { lsof -nP -iTCP:"$1" -sTCP:LISTEN -t 2>/dev/null | head -1; }

require_port_free() {
  local port=$1 owner
  owner=$(port_owner "$port")
  if [ -n "$owner" ]; then
    die "Port $port is in use by pid $owner ($(ps -p "$owner" -o command= | cut -c1-80)). Stop it and retry."
  fi
}

stop_service() {
  local name=$1 pid=$2 i
  kill "$pid" 2>/dev/null
  for i in $(seq 1 30); do
    kill -0 "$pid" 2>/dev/null || break
    sleep 0.5
  done
  if kill -0 "$pid" 2>/dev/null; then
    kill -9 "$pid" 2>/dev/null
    warn "$name (pid $pid) didn't stop in 15s: killed"
  fi
  rm -f "$RUN/$name.pid"
  ok "$name stopped (pid $pid)"
}

wait_for() { # name url timeout pid-function: polls url until it answers 2xx, the process dies, or time runs out
  local name=$1 url=$2 timeout=$3 pidfn=$4 log="$RUN/$1.log" start=$SECONDS
  until curl -fs -o /dev/null "$url"; do
    if [ -z "$($pidfn)" ]; then
      bad "$name exited during startup. Last 30 lines of $log:"
      tail -n 30 "$log" | sed 's/^/  | /'
      return 1
    fi
    if (( SECONDS - start >= timeout )); then
      bad "$name not ready at $url after ${timeout}s. Last 30 lines of $log:"
      tail -n 30 "$log" | sed 's/^/  | /'
      return 1
    fi
    sleep 1
  done
  ok "$name ready in $(( SECONDS - start ))s"
}

# ---- services -----------------------------------------------------------------------------------------------

start_postgres() {
  compose up -d --wait postgres >"$RUN/postgres-start.log" 2>&1 || {
    bad "Postgres didn't start. Output:"; sed 's/^/  | /' "$RUN/postgres-start.log"; return 1; }
  ok "Postgres ready on localhost:5432 (db $DB_NAME, user $DB_USER)"
}

start_backend() {
  [ -n "$(backend_pid)" ] && { ok "backend already running (pid $(backend_pid))"; return 0; }
  require_port_free "$BACKEND_PORT"
  echo "  ..    building backend jar (log: .run/backend-build.log)"
  if ! ./gradlew --console=plain -q bootJar >"$RUN/backend-build.log" 2>&1; then
    bad "backend build failed. Last 30 lines of .run/backend-build.log:"
    tail -n 30 "$RUN/backend-build.log" | sed 's/^/  | /'
    return 1
  fi
  local jar
  jar=$(ls build/libs/recipes-*.jar 2>/dev/null | grep -v -- '-plain\.jar$' | head -1)
  [ -n "$jar" ] || { bad "no jar in build/libs after bootJar"; return 1; }
  # exec: the recorded pid is the JVM itself. The datasource is always the compose database, whatever DB_* the
  # shell exports (e.g. production secret references).
  (export SPRING_PROFILES_ACTIVE=dev DB_URL="jdbc:postgresql://localhost:5432/$DB_NAME" DB_USERNAME="$DB_USER" \
      DB_PASSWORD="$DB_PASSWORD"; exec nohup java -jar "$jar" >"$RUN/backend.log" 2>&1) &
  echo $! >"$RUN/backend.pid"
  wait_for backend "$HEALTH_URL" "$BACKEND_TIMEOUT" backend_pid
}

start_frontend() {
  [ -n "$(frontend_pid)" ] && { ok "frontend already running (pid $(frontend_pid))"; return 0; }
  require_port_free "$FRONTEND_PORT"
  # Node runs vite directly (not via npm) and exec replaces the subshell, so the recorded pid is the server itself.
  (cd recipe-ui && export VITE_AUTH_MODE=dev \
      && exec nohup node node_modules/vite/bin/vite.js --port "$FRONTEND_PORT" --strictPort >"$RUN/frontend.log" 2>&1) &
  echo $! >"$RUN/frontend.pid"
  wait_for frontend "$FRONTEND_URL" "$FRONTEND_TIMEOUT" frontend_pid
}

stop_backend()  { local pid; pid=$(backend_pid);  [ -n "$pid" ] && stop_service backend "$pid";  return 0; }
stop_frontend() { local pid; pid=$(frontend_pid); [ -n "$pid" ] && stop_service frontend "$pid"; return 0; }

recipe_count() { psql_db -tAc "SELECT count(*) FROM recipe" 2>/dev/null; }

seed() {
  psql_db -tAc "SELECT 1 FROM pg_tables WHERE schemaname = 'public' AND tablename = 'recipe'" 2>/dev/null | grep -q 1 \
    || die "The database has no schema yet: run make up (the backend applies the migrations) first."
  psql_db --single-transaction -f - <"$SEED" >/dev/null || die "Seeding failed (scripts/dev/seed.sql)."
  ok "seeded: $(recipe_count) recipes (scripts/dev/seed.sql)"
}

anthropic_mode() { echo "${ANTHROPIC_MODE:-stub}"; }

print_urls() {
  echo
  echo "  UI        $FRONTEND_URL   (signed in as Dev User)"
  echo "  API       $BACKEND_URL/api/v1/   (header: Authorization: Bearer dev-token)"
  echo "  Health    $HEALTH_URL"
  echo "  Anthropic $(anthropic_mode)$( [ "$(anthropic_mode)" = stub ] && echo ': fixtures, no API key needed. Try importing http://recipes.test/pomodoro')"
  echo "  Logs      .run/backend.log  .run/frontend.log   (make logs)"
}

# ---- commands -----------------------------------------------------------------------------------------------

cmd_up() {
  require_docker
  local start=$SECONDS
  start_postgres || exit 1
  start_backend || exit 1
  if [ "$(recipe_count)" = "0" ]; then
    seed
  else
    ok "kept existing data: $(recipe_count) recipes (make reset-db for a fresh seed)"
  fi
  start_frontend || exit 1
  echo "up: ready in $(( SECONDS - start ))s"
  print_urls
}

cmd_down() {
  stop_frontend
  stop_backend
  if docker info >/dev/null 2>&1; then
    compose stop postgres >/dev/null 2>&1 && ok "Postgres stopped (data kept; make reset-db to start over)"
  fi
  local left=""
  for port in $BACKEND_PORT $FRONTEND_PORT; do
    [ -n "$(port_owner "$port")" ] && left="$left $port"
  done
  if [ -n "$left" ]; then
    warn "still listening on port(s)$left, not started by make up"
  fi
  echo "down: done"
}

cmd_status() {
  local all=0 pid
  if docker info >/dev/null 2>&1 && [ -n "$(compose ps --status running -q postgres 2>/dev/null)" ]; then
    ok "Postgres running"
  else
    bad "Postgres not running"; all=1
  fi
  pid=$(backend_pid)
  if [ -z "$pid" ]; then
    bad "backend not running"; all=1
  elif curl -fs -o /dev/null "$HEALTH_URL"; then
    ok "backend pid $pid, healthy at $HEALTH_URL"
  else
    bad "backend pid $pid, not healthy at $HEALTH_URL (see .run/backend.log)"; all=1
  fi
  pid=$(frontend_pid)
  if [ -z "$pid" ]; then
    bad "frontend not running"; all=1
  elif curl -fs -o /dev/null "$FRONTEND_URL"; then
    ok "frontend pid $pid, serving $FRONTEND_URL"
  else
    bad "frontend pid $pid, not answering at $FRONTEND_URL (see .run/frontend.log)"; all=1
  fi
  if [ $all -eq 0 ]; then echo "status: up"; else echo "status: not fully up (make up)"; fi
  return $all
}

cmd_logs() {
  local lines=${LINES:-50} service=${SERVICE:-}
  for s in backend frontend; do
    if [ -z "$service" ] || [ "$service" = "$s" ]; then
      echo "==== .run/$s.log (last $lines lines) ===="
      if [ -f "$RUN/$s.log" ]; then tail -n "$lines" "$RUN/$s.log"; else echo "(no log yet)"; fi
    fi
  done
  if [ "$service" = postgres ]; then
    echo "==== postgres (last $lines lines) ===="
    compose logs --no-color --tail "$lines" postgres
  fi
}

cmd_seed() {
  require_docker
  [ -n "$(compose ps --status running -q postgres 2>/dev/null)" ] || die "Postgres isn't running: make up first."
  seed
}

cmd_reset_db() {
  require_docker
  local was_running=0
  [ -n "$(backend_pid)" ] && was_running=1
  start_postgres || exit 1
  stop_backend
  psql_db -c "SET client_min_messages = warning; DROP SCHEMA public CASCADE; CREATE SCHEMA public;" >/dev/null || die "Couldn't drop the schema."
  ok "dropped every table"
  start_backend || exit 1   # Flyway recreates the schema on startup
  seed
  if [ $was_running -eq 0 ]; then
    stop_backend
  fi
  echo "reset-db: done"
}

case "${1:-}" in
  up)       cmd_up ;;
  down)     cmd_down ;;
  status)   cmd_status ;;
  logs)     cmd_logs ;;
  seed)     cmd_seed ;;
  reset-db) cmd_reset_db ;;
  *) echo "Usage: $0 up|down|status|logs|seed|reset-db" >&2; exit 2 ;;
esac
