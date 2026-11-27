#!/usr/bin/env bash
# One-command deploy/update, run ON THE DROPLET from deploy/droplet/:   ./deploy.sh
# 1) get the latest code  2) build images  3) restart only what changed  4) wait until healthy  5) clean up
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f .env ]; then
  echo "Missing .env -> cp .env.example .env and fill it in first." >&2
  exit 1
fi

if git -C ../.. rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "==> Pulling latest code"
  git -C ../.. pull --ff-only
fi

echo "==> Building images one at a time (first build takes several minutes)"
# One after the other, not in parallel: two builds at once can run a small server out of memory.
docker compose build backend
docker compose build frontend

echo "==> Starting / updating containers"
docker compose up -d

echo "==> Waiting for the backend to be healthy"
for i in $(seq 1 60); do
  status=$(docker inspect -f '{{.State.Health.Status}}' "$(docker compose ps -q backend)" 2>/dev/null || echo starting)
  if [ "$status" = "healthy" ]; then echo "    backend is healthy"; break; fi
  if [ "$i" = 60 ]; then
    echo "Backend did not become healthy. Last logs:" >&2
    docker compose logs --tail=80 backend >&2
    exit 1
  fi
  sleep 5
done

echo "==> Checking through Nginx"
curl -fsS -o /dev/null -w "    frontend via 127.0.0.1:3090 -> HTTP %{http_code}\n" http://127.0.0.1:3090/ || true
curl -fsS -w "\n" http://127.0.0.1:8090/api/fees || true

echo "==> Removing old, unused images"
docker image prune -f >/dev/null

docker compose ps
echo "Done. Open https://minipay.loopingbinary.com"
