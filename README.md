# Bug Tracker для студенческих проектов

Система трекинга багов: тестировщик заводит тикет (описание, шаги воспроизведения, вложения, приоритет), разработчик берёт баг в работу, тестировщик проверяет и закрывает либо возвращает на доработку. В тикете фиксируются дедлайн, ответственный, релиз исправления и ссылки на коммиты/MR.

## Стек

- **Backend:** Java 21, Spring Boot 4.1, Gradle
- **Frontend:** React 19, Vite, TypeScript
- **БД:** PostgreSQL 16
- **Инфраструктура:** Docker Compose (разработка и прод)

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

### Разработка (hot reload)

```bash
cp .env.example .env                              # один раз; задай пароль БД (в PowerShell: Copy-Item .env.example .env)
docker compose -f docker-compose.dev.yml up -d    # только PostgreSQL
cd server && ./gradlew bootRun                    # backend: http://localhost:8080/api (нужен JDK 21)
cd client && npm install && npm run dev           # frontend: http://localhost:5173, /api проксируется на :8080
```

### Полный стек (проверка и деплой на VPS)

```bash
cp .env.example .env      # задай POSTGRES_PASSWORD и APP_JWT_SECRET
docker compose up --build
# клиент: http://localhost (nginx проксирует /api на сервер)
# API:    http://localhost:8080/api
```

Порты публикации задаются в `.env`: `APP_PORT` (по умолчанию 80) и `SERVER_PORT` (по умолчанию 8080). Если порт занят, поменяй значение и открывай клиент по нему (например, `APP_PORT=8081` → http://localhost:8081).

Вложения хранятся в локальной папке сервера (`app.file-storage.dir`, по умолчанию `./data/files`). В полном стеке она вынесена в volume `server_data` (монтируется в `/app/data`), поэтому файлы переживают пересоздание контейнера `server`.

## Проверка

```bash
# API-тесты: Testcontainers сам поднимает PostgreSQL 16 в Docker,
# локальная БД и запущенный backend не нужны
cd server && ./gradlew test

# Полный стек одной командой (клиент + API + БД)
docker compose up --build -d

# E2E-тесты Playwright на изолированном стенде (Windows cmd)
e2e.cmd
```

E2E-стенд описан в `docker-compose.e2e.yml`: клиент на http://localhost:15173,
API на http://localhost:18080/api, отдельная PostgreSQL на localhost:55432.
Скрипт `e2e.cmd` сам собирает стенд, запускает тесты и удаляет контейнеры
вместе с тестовой БД; отчёт — в `client/playwright-report/`.

Для интерактивного запуска: `e2e-ui.cmd` → http://localhost:9323 (Playwright UI Mode).
Стенд остаётся работать, пока его не остановить командой `e2e-stop.cmd`.

Тестовый контур — минимальный по правилам проекта: smoke-проверки API
(регистрация/вход, CRUD проекта, участников и тикета, матрица прав 401/403)
и сквозной сценарий жизненного цикла бага — от создания тикета с файлом до
закрытия после проверки. Для тестов нужен запущенный Docker: Testcontainers
поднимает отдельный PostgreSQL 16 (диалект PostgreSQL, не H2).
