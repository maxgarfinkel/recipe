#!/usr/bin/env bash
set -euo pipefail

: "${VPS_USER:?VPS_USER is not set. Export it before running: export VPS_USER=<your-vps-user>}"
: "${VPS_HOST:?VPS_HOST is not set. Export it before running: export VPS_HOST=<your-vps-ip-or-hostname>}"
: "${REMOTE_DIR:?REMOTE_DIR is not set. Export it before running: export REMOTE_DIR=~/recipes}"

cd "$(dirname "$0")"

# Deploy only committed code: the VPS pulls from the remote, so uncommitted changes would be neither tested nor
# deployed. Untracked files count too (gitignored ones don't).
if [ -n "$(git status --porcelain)" ]; then
  echo "==> Refusing to deploy: the working tree has uncommitted or untracked changes:" >&2
  git status --short >&2
  echo "    Commit or stash them, then deploy again." >&2
  exit 1
fi

echo "==> Running every test (make test e2e) before deploying..."
if ! make test e2e; then
  echo "==> Refusing to deploy: make test e2e failed (logs in build/logs/ and .run/e2e/)." >&2
  exit 1
fi

echo "==> Pushing local commits..."
git push

echo "==> Deploying to $VPS_HOST..."
ssh "$VPS_USER@$VPS_HOST" bash -l <<EOF
  set -euo pipefail
  cd $REMOTE_DIR
  git pull
  op run --env-file=.env --no-masking -- docker compose -f compose.prod.yaml up -d --build
  docker image prune -f
EOF

echo "==> Done. Tailing logs (Ctrl-C to stop)..."
ssh "$VPS_USER@$VPS_HOST" bash -l -c "cd $REMOTE_DIR && op run --env-file=.env --no-masking -- docker compose -f compose.prod.yaml logs --tail=50 -f"