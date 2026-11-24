# client — SPA на React 19 + Vite + TypeScript

Читай корневой [README](../README.md) и [AGENTS.md](../AGENTS.md) — общие команды и правила там.

## Разработка

```bash
npm install
npm run dev      # http://localhost:5173, /api проксируется на http://localhost:8080
```

Требуется запущенный backend (см. корневой README) или БД + `./gradlew bootRun`.

## E2E-тесты

Тесты на Playwright Test проходят по реальному интерфейсу и работают с тем же API,
что и UI (`/api` через прокси Vite или nginx). Для запуска нужен поднятый стек:
backend, PostgreSQL и клиент.

```bash
# один раз: браузер Chromium (и ffmpeg для видео падений)
npx playwright install chromium

npm run test:e2e          # обычный headless-прогон
npm run test:e2e:ui       # UI Mode: шаги, DOM, сеть и консоль в реальном времени
npm run test:e2e:headed   # видимый браузер
npm run test:e2e:report   # открыть HTML-отчёт после прогона
npm run test:e2e:codegen  # записать действия в браузере
```

По умолчанию тесты идут на `http://localhost:5173` (Vite). Для полного Docker-стека
задай адрес клиента, например
`E2E_BASE_URL=http://localhost:8081 npm run test:e2e` (`APP_PORT` из `.env`).

### Запуск в Docker (изолированный стенд + UI Mode)

Из корня репозитория:

```bash
docker compose -f docker-compose.e2e.yml up --build
```

Поднимает отдельный стенд по `docker-compose.e2e.yml` и Playwright UI Mode на
http://localhost:9323 — тесты запускаются вручную, с пошаговым просмотром DOM,
сети и консоли. Действия браузера замедлены через `SLOWMO` в
`docker-compose.e2e.yml` (сейчас 800 мс), чтобы шаги было видно; таймаут теста
при этом растёт автоматически. Уже записанный trace можно проигрывать
медленнее — кнопка скорости в панели переключает 0.5x / 1x / 2x.
Порты стенда:

- клиент — http://localhost:15173
- API — http://localhost:18080/api
- PostgreSQL — localhost:55432

Тесты идут внутри Docker-сети на `http://client`, поэтому занятые порты 5173/8080
не мешают. Результаты и HTML-отчёт складываются в `client/test-results/` и
`client/playwright-report/`. Остановить стенд и удалить тестовую БД:
`docker compose -f docker-compose.e2e.yml down -v`.

Headless-прогон на этом стенде — локально:
`E2E_BASE_URL=http://localhost:15173 npm run test:e2e` (нужны Node и Chromium —
`npx playwright install chromium`).

Тесты последовательные (одна общая БД): каждый создаёт уникальные пользователей,
проект и тикеты через API, а проверяемый сценарий проходит через UI; вход — через
форму логина, поэтому шаг виден в UI Mode. Созданные
проекты удаляются после теста вместе с тикетами и участниками. При падении
сохраняются скриншот и видео (`test-results/`), на первом ретрае — trace; HTML-отчёт
открывается `npm run test:e2e:report` из `playwright-report/`.

## Сборка

```bash
npm run build    # проверка типов (tsc -b) + production-сборка в dist/
npm run lint
```

Прод-сборка используется в Docker (nginx отдаёт `dist/` и проксирует `/api` — см. `Dockerfile` и `deploy/nginx.conf`).
