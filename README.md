# Bug Tracker для студенческих проектов

Система трекинга багов: тестировщик заводит тикет (описание, шаги воспроизведения, вложения, приоритет), разработчик берёт баг в работу, тестировщик проверяет и закрывает либо возвращает на доработку. В тикете фиксируются дедлайн, ответственный, релиз исправления и ссылки на коммиты/MR.

## Стек

- **Backend:** Java 21, Spring Boot 4.1, Gradle
- **Frontend:** React 19, Vite, TypeScript
- **БД:** PostgreSQL 16
- **Инфраструктура:** Docker Compose (разработка и прод), Caddy (HTTPS на проде)

## Структура репозитория

```
client/    — веб-клиент (React + Vite + TypeScript)
server/    — серверная часть (Spring Boot, Gradle)
docs/      — ТЗ, диаграммы, макеты
prompts/   — промты для ИИ-ассистента (выполняются по порядку)
```

## Документация

- [ТЗ](docs/01_тз.md)
- [Диаграммы](docs/diagrams/) — классы, варианты использования, информационная архитектура, состояния, последовательности, процессы (текстовые версии + HQ-картинки в `docs/origin/`)
- [Макеты Figma](docs/03_figma.md)

## Запуск

### Полный стек в Docker (локально)

```bash
cp .env.example .env      # один раз: задай POSTGRES_PASSWORD и APP_JWT_SECRET
docker compose up --build -d
```

Сайт — `http://localhost:<APP_PORT>` (`APP_PORT` из `.env`, по умолчанию 80), Caddy проксирует его на nginx клиента, nginx — `/api` на сервер.
API — `http://localhost:<SERVER_PORT>/api` (по умолчанию 8080). Остановка: `docker compose down`.

### Разработка (hot reload)

```bash
cp .env.example .env                              # один раз; задай пароль БД (в PowerShell: Copy-Item .env.example .env)
docker compose -f docker-compose.dev.yml up -d    # только PostgreSQL
cd server && ./gradlew bootRun                    # backend: http://localhost:8080/api (нужен JDK 21)
cd client && npm install && npm run dev           # frontend: http://localhost:5173, /api проксируется на :8080
```

Порты публикации задаются в `.env`: `APP_PORT` (HTTP, по умолчанию 80), `HTTPS_PORT` (HTTPS, по умолчанию 443) и `SERVER_PORT` (по умолчанию 8080). Если порт занят, поменяй значение и открывай клиент по нему (например, `APP_PORT=8081` → http://localhost:8081).

Вложения хранятся в локальной папке сервера (`app.file-storage.dir`, по умолчанию `./data/files`). В полном стеке она вынесена в volume `server_data` (монтируется в `/app/data`), поэтому файлы переживают пересоздание контейнера `server`.

## Развёртывание (VPS)

Прод — один сервер: Ubuntu 26.04 LTS, 1 vCPU / 1 ГБ RAM, 2 ГБ swap, IP `46.173.214.143`. Домена нет, поэтому HTTPS настроен по IP через Caddy: **https://46.173.214.143/**. Caddy получает публичный короткоживущий сертификат Let's Encrypt для IP-адреса (профиль `shortlived`) и продлевает его автоматически; HTTP на порту 80 перенаправляется на HTTPS. Конфигурация — [`deploy/Caddyfile`](deploy/Caddyfile).

Стек живёт в `/opt/bugtracker` и поднят через `docker compose` из корневого `docker-compose.yml`:

| Сервис | Порт | Доступ снаружи |
|---|---|---|
| `caddy` (HTTPS-фасад) | 80, 443 | да |
| `client` (nginx + статика) | 80 | нет, только внутри Docker |
| `server` (Spring Boot) | 8080 | нет, только `127.0.0.1` |
| `db` (PostgreSQL 16) | 5432 | нет, только `127.0.0.1` |

Что настроено на сервере:

- вход по SSH-ключу под `root`, вход по паролю отключён (`PermitRootLogin prohibit-password`);
- UFW: входящие запрещены, открыты 22/80/443; `fail2ban` следит за sshd;
- автоматические обновления пакетов (`unattended-upgrades`), часовой пояс `Asia/Tomsk`;
- Docker 29 + Compose 2.40, логи контейнеров ограничены 10 МБ × 3 файла;
- секреты (пароль PostgreSQL, `APP_JWT_SECRET`) — в `/opt/bugtracker/.env` с правами `600`, в git не попадают;
- доступ к репозиторию — deploy key сервера с правами read-only, персональные токены не используются;
- память и диск настроены под 1 ГБ RAM и HDD, бэкенд перезапускается ночью — см. ниже.

### Память и медленный диск

JVM + Docker + PostgreSQL занимают почти всю гигабайтную память. Под давлением ядро
вытесняло страницы JVM в swap на HDD, а случайное чтение 4 КБ там стоит ~100 мс:
первые запросы после простоя висели десятками секунд, и nginx отдавал 504.

Что применено на сервере:

- [`deploy/vps-tuning.sh`](deploy/vps-tuning.sh) — `vm.swappiness=1` (не вытеснять память JVM
  в swap, пока есть файловый кэш) и `read_ahead_kb=256` вместо 8 МБ (readahead на таком
  диске только засоряет page cache при загрузке классов);
- [`deploy/docker-compose.override.yml`](deploy/docker-compose.override.yml) — лимиты JVM
  (`-Xmx256m`, SerialGC, потолки Metaspace, код-кэша и direct-памяти). Копируется в
  `/opt/bugtracker/` и подхватывается автоматически, образ пересобирать не нужно.

Кэш страниц и кэш сборки Docker **не чистим**: первый даёт быстрый отклик, второй
экономит 10+ минут при следующей сборке.

### Ночное обслуживание

Каждый день в 04:00 (Asia/Tomsk) systemd-таймер запускает
[`deploy/nightly-maintenance.sh`](deploy/nightly-maintenance.sh): перезапускает только
`server`, ждёт готовности, логинится служебным аккаунтом и запрашивает список проектов
(прогрев Hibernate/JDBC), затем удаляет висячие образы и ужимает журнал systemd.
Лог — `/var/log/bugtracker-maintenance.log`. Пакет `cron` на сервере не установлен,
поэтому используется таймер systemd.

Установка (один раз):

```bash
install -m 755 deploy/nightly-maintenance.sh /usr/local/sbin/bugtracker-nightly
install -m 644 deploy/bugtracker-nightly.service deploy/bugtracker-nightly.timer /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now bugtracker-nightly.timer

systemctl list-timers bugtracker-nightly.timer   # проверить следующее срабатывание
```

Служебный аккаунт `warmup@bugtracker.local` создаётся один раз через `POST /api/auth/register`,
пароль хранится в `/etc/bugtracker-warmup` с правами `600`.

### Релизы и обновление

Разработка идёт в `main`, а на проде работает ветка `release`. Pull request с фичами и багфиксами вливаются в `main` через **Rebase and merge** — история `main` остаётся линейной, без merge-коммитов. После проверки создаётся pull request из `main` в `release` (вливается merge-коммитом) с версией в заголовке (`vMAJOR.MINOR.PATCH`, например `v1.1.0`) и описанием того, что добавилось в релизе. После ревью и merge PR прод обновляется; история версий также ведётся в [CHANGELOG.md](CHANGELOG.md).

Код на сервере — обычный git-клон ветки `release`. После публикации релиза на сервере выполнить

```bash
ssh root@46.173.214.143     # или алиас bugtracker-vps из ~/.ssh/config
/root/update.sh
```

Скрипт делает `git pull --ff-only` (подтягивает `release`), пересобирает образы, пересоздаёт `client` и `server` (БД не трогает), удаляет старые образы и печатает статус контейнеров. API после перезапуска поднимается за 1–3 минуты — это нормально для 1 vCPU и медленного диска.

Проверка после обновления:

```bash
curl -s -o /dev/null -w '%{http_code}\n' https://46.173.214.143/          # 200
curl -s -o /dev/null -w '%{http_code}\n' https://46.173.214.143/api/projects  # 401
curl -s -o /dev/null -w '%{http_code}\n' http://46.173.214.143/           # 308 → HTTPS
```

### Резервная копия

Данные лежат в docker-томах `bugtracker_pgdata` (БД) и `bugtracker_server_data` (вложения).

```bash
# дамп БД
ssh root@46.173.214.143 'cd /opt/bugtracker && docker compose exec -T db pg_dump -U bugtracker bugtracker' > backup.sql

# архив вложений
ssh root@46.173.214.143 'cd /opt/bugtracker && docker compose exec -T server tar -czf - -C /app/data .' > files.tar.gz
```

Восстановление БД: `cat backup.sql | ssh root@46.173.214.143 'cd /opt/bugtracker && docker compose exec -T db psql -U bugtracker bugtracker'`.

### E2E-стенд на сервере

`e2e-up.sh` сам подтягивает свежий `release` (`git pull --ff-only`), останавливает прод (на 1 ГБ RAM два Spring Boot не живут), собирает стенд и открывает его порты в UFW.

```bash
ssh root@46.173.214.143
cd /opt/bugtracker

deploy/e2e-up.sh              # свежий release + остановка прода + запуск стенда
deploy/e2e-up.sh --keep-prod  # не трогать прод (если хватает памяти)

deploy/e2e-down.sh            # снести стенд, почистить и вернуть прод
```

После запуска:

- клиент стенда — **http://46.173.214.143:15173** (открывается напрямую);
- Playwright UI Mode — только через **http://localhost:9323** после туннеля.

UI Mode по `http://46.173.214.143:9323` не загрузится: Playwright использует service worker, а браузер разрешает его только в secure context (HTTPS или localhost). Поэтому нужен туннель:

```bash
ssh -N -L 9323:127.0.0.1:9323 root@46.173.214.143
# затем открой http://localhost:9323
```

`e2e-up.sh` открывает порты `15173` и `9323` в UFW, а `e2e-down.sh` закрывает их обратно. Но UI Mode по `http://IP` всё равно не заработает: Playwright требует полноценный secure context — и service worker, и `crypto.subtle`. Настройки вроде `devtools.serviceWorkers.testing.enabled` в Firefox включают только service worker, а `crypto.subtle` на `http://` остаётся `undefined`, и тесты падают с `crypto.subtle is undefined`. Поэтому нужен `localhost` (туннель выше) либо локальный запуск Playwright против стенда:

```bash
cd client
E2E_BASE_URL=http://46.173.214.143:15173 npx playwright test --ui
```

UI Mode работает без авторизации: любой, кто знает адрес, может запускать тесты и видеть тестовую БД, поэтому стенд не стоит держать включённым постоянно. `e2e-down.sh` удаляет тома тестовой БД и вложений, образы `bugtracker-e2e-*`, кэш сборки и каталоги отчётов, закрывает порты в UFW, затем снова запускает прод-контейнеры.

## Проверка

```bash
# API-тесты: Testcontainers сам поднимает PostgreSQL 16 в Docker,
# локальная БД и запущенный backend не нужны
cd server && ./gradlew test

# Полный стек одной командой (клиент + API + БД)
docker compose up --build -d

# E2E-стенд с Playwright UI Mode
docker compose -f docker-compose.e2e.yml up --build
```

Стенд: клиент на http://localhost:15173, API на http://localhost:18080/api,
отдельная PostgreSQL на localhost:55432. UI Mode открывается на
http://localhost:9323 — тесты запускаются вручную, с пошаговым просмотром DOM,
сети и консоли; действия замедлены (`SLOWMO`), чтобы шаги было видно. Тесты идут
внутри Docker-сети на `http://client`, поэтому занятые
порты 5173/8080 не мешают; отчёт — в `client/playwright-report/`. Остановить и
удалить тестовую БД: `docker compose -f docker-compose.e2e.yml down -v`.
Остальные команды — в [client/README.md](client/README.md#e2e-тесты).

> Если Windows зарезервировал порты стенда, перезапусти службу NAT, чтобы освободить диапазон:
> `net stop winnat`, затем `net start winnat`.

Тестовый контур — минимальный по правилам проекта: smoke-проверки API
(регистрация/вход, CRUD проекта, участников и тикета, матрица прав 401/403)
и сквозной сценарий жизненного цикла бага — от создания тикета с файлом до
закрытия после проверки. Для тестов нужен запущенный Docker: Testcontainers
поднимает отдельный PostgreSQL 16 (диалект PostgreSQL, не H2).
