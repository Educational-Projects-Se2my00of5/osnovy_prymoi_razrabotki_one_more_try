#!/usr/bin/env bash
# Поднимает изолированный E2E-стенд с Playwright UI Mode.
# На сервере с 1 ГБ RAM по умолчанию останавливает прод-стек, иначе двум
# Spring Boot не хватит памяти. Если прод должен работать — флаг --keep-prod.
set -euo pipefail

cd "$(dirname "$0")/.."

MARKER=/tmp/bugtracker-e2e.prod-stopped
KEEP_PROD=0

for arg in "$@"; do
  case "$arg" in
    --keep-prod) KEEP_PROD=1 ;;
    -h|--help)
      echo "Использование: deploy/e2e-up.sh [--keep-prod]"
      echo "  --keep-prod  не останавливать прод-стек (нужно больше памяти)"
      exit 0
      ;;
    *)
      echo "Неизвестный аргумент: $arg" >&2
      exit 2
      ;;
  esac
done

compose() {
  docker compose -f docker-compose.e2e.yml "$@"
}

# Каталоги нужны как точки монтирования и должны существовать до up.
mkdir -p client/test-results client/playwright-report

avail=$(awk '/MemAvailable/ {print int($2 / 1024)}' /proc/meminfo)
echo "Доступно RAM: ${avail} МБ"

if [ "$KEEP_PROD" -eq 1 ]; then
  echo "Прод-стек остаётся запущенным (--keep-prod)."
  if [ "$avail" -lt 700 ]; then
    echo "Внимание: памяти мало, возможен сильный swap. Без --keep-prod прод остановился бы."
  fi
else
  if docker compose ps --status running --services | grep -qx server; then
    echo "Останавливаю прод-стек, чтобы освободить память..."
    docker compose stop
    touch "$MARKER"
  fi
fi

echo "Собираю и запускаю E2E-стенд..."
compose up -d --build --remove-orphans

echo "Жду готовности API (до 4 минут)..."
code=000
for _ in $(seq 1 120); do
  code=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:18080/api/projects || true)
  if [ "$code" = "401" ] || [ "$code" = "200" ]; then
    break
  fi
  sleep 2
done

if [ "$code" != "401" ] && [ "$code" != "200" ]; then
  echo "API не поднялся: HTTP $code. Логи: docker compose -f docker-compose.e2e.yml logs server" >&2
  exit 1
fi

echo
echo "E2E-стенд запущен:"
echo "  UI Mode:  http://127.0.0.1:9323"
echo "  клиент:   http://127.0.0.1:15173"
echo "  API:      http://127.0.0.1:18080/api"
echo
echo "Порты наружу закрыты UFW. Проброс на свою машину:"
echo "  ssh -N -L 9323:127.0.0.1:9323 -L 15173:127.0.0.1:15173 root@46.173.214.143"
echo "затем открой http://localhost:9323"
echo
echo "Остановить и почистить: deploy/e2e-down.sh"
