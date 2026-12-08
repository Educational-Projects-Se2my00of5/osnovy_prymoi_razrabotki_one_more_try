#!/usr/bin/env bash
# Останавливает E2E-стенд, удаляет его данные и образы, освобождает память.
# Если перед запуском стенда прод останавливался (deploy/e2e-up.sh), поднимает его обратно.
set -euo pipefail

cd "$(dirname "$0")/.."

MARKER=/tmp/bugtracker-e2e.prod-stopped

compose() {
  docker compose -f docker-compose.e2e.yml "$@"
}

echo "Останавливаю E2E-стенд и удаляю его тома (БД и вложения)..."
compose down -v --remove-orphans

# Убираем открытые e2e-up.sh порты, чтобы не оставлять лишнюю поверхность атаки.
close_port() {
  if command -v ufw >/dev/null 2>&1 && ufw status 2>/dev/null | grep -q '^Status: active'; then
    ufw delete allow "$1/tcp" >/dev/null 2>&1 || true
  fi
}

echo "Закрываю порты E2E в UFW..."
close_port 15173
close_port 9323

echo "Удаляю образы E2E-стенда..."
if docker images --format '{{.Repository}}' | grep -q '^bugtracker-e2e-'; then
  docker images --format '{{.Repository}}:{{.Tag}}' \
    | grep '^bugtracker-e2e-' \
    | xargs -r docker image rm -f || true
fi

echo "Чищу неиспользуемые образы и кэш сборки..."
docker image prune -f
docker builder prune -f

rm -rf client/test-results client/playwright-report

if [ -f "$MARKER" ]; then
  rm -f "$MARKER"
  echo "Возвращаю прод-стек..."
  docker compose up -d
else
  echo "Прод-стек не останавливался, ничего не поднимаю."
fi

echo
echo "Память:"
free -m | sed -n '1,2p'
echo
echo "Диск:"
docker system df
