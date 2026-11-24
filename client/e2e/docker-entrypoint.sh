#!/bin/sh
set -eu

# Ждём, пока backend за nginx начнёт отвечать на /api: 401 для защищённого
# эндпоинта или 200, если он вдруг открыт. Не дольше 120 секунд.
code=000
i=0
while [ "$i" -lt 120 ]; do
  code=$(curl -s -o /dev/null -w '%{http_code}' http://client/api/projects || true)
  if [ "$code" = "401" ] || [ "$code" = "200" ]; then
    break
  fi
  i=$((i + 1))
  sleep 1
done

if [ "$code" != "401" ] && [ "$code" != "200" ]; then
  echo "Backend не ответил: HTTP $code"
  exit 1
fi

exec "$@"
