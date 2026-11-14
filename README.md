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
- [Диаграммы](docs/diagrams/) — классы, варианты использования, ER (текстовые исходники + картинки)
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
cp .env.example .env      # задай POSTGRES_PASSWORD
docker compose up --build
# клиент: http://localhost (nginx проксирует /api на сервер)
# API:    http://localhost:8080/api
```
