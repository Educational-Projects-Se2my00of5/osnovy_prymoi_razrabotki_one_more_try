#!/usr/bin/env bash
# Ночное обслуживание Bug Tracker на VPS 1 vCPU / 1 ГБ RAM / HDD.
# Перезапускает только backend (свежая куча, рабочий набор снова в RAM),
# ждёт готовности, прогревает JPA-путь и чистит мусор.
# Устанавливается в /usr/local/sbin/bugtracker-nightly, лог — /var/log/bugtracker-maintenance.log.
set -u

COMPOSE_DIR=/opt/bugtracker
API=http://127.0.0.1:8080/api
LOG=/var/log/bugtracker-maintenance.log

cd "$COMPOSE_DIR" || { echo "$(date -Is) нет каталога $COMPOSE_DIR" >>"$LOG"; exit 1; }
log() { echo "$(date -Is) $*" >>"$LOG"; }

log "=== старт: swap $(free -m | awk '/Swap:/{print $3}') МБ, доступно $(free -m | awk '/Mem:/{print $7}') МБ ==="

# 1. Перезапуск backend
if ! docker compose restart server >>"$LOG" 2>&1; then
    log "ОШИБКА: docker compose restart server"
    exit 1
fi

# 2. Готовность: на HDD старт занимает 1-3 минуты, ждём до 15
ready=0
for i in $(seq 1 180); do
    code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "$API/projects")
    if [ "$code" = "401" ]; then ready=1; break; fi
    sleep 5
done
if [ "$ready" != "1" ]; then
    log "ОШИБКА: backend не ответил 401 за 15 минут"
    exit 1
fi
log "backend готов (~$((i * 5)) с)"

# 3. Прогрев: логин служебного аккаунта + список проектов.
#    Загружает Hibernate/JDBC-классы и страницы в RAM до утра.
if [ -r /etc/bugtracker-warmup ]; then
    # shellcheck source=/dev/null
    . /etc/bugtracker-warmup
    token=$(curl -s --max-time 180 -H 'Content-Type: application/json' \
        -d "{\"email\":\"$WARMUP_EMAIL\",\"password\":\"$WARMUP_PASSWORD\"}" \
        "$API/auth/login" | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
    if [ -n "$token" ]; then
        curl -s -o /dev/null --max-time 180 -H "Authorization: Bearer $token" "$API/projects"
        log "прогрев выполнен"
    else
        log "ПРЕДУПРЕЖДЕНИЕ: не удалось войти служебным аккаунтом"
    fi
else
    log "ПРЕДУПРЕЖДЕНИЕ: нет /etc/bugtracker-warmup, прогрев пропущен"
fi

# 4. Чистка: висячие образы после деплоя и журнал systemd.
#    Page cache не трогаем — он и даёт быстрый отклик;
#    кэш сборки тоже: он экономит 10+ минут при следующей сборке.
docker image prune -f >>"$LOG" 2>&1
journalctl --vacuum-size=100M >>"$LOG" 2>&1

log "=== готово: swap $(free -m | awk '/Swap:/{print $3}') МБ, доступно $(free -m | awk '/Mem:/{print $7}') МБ ==="
