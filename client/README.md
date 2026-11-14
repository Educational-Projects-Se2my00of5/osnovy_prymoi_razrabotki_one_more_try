# client — SPA на React 19 + Vite + TypeScript

Читай корневой [README](../README.md) и [AGENTS.md](../AGENTS.md) — общие команды и правила там.

## Разработка

```bash
npm install
npm run dev      # http://localhost:5173, /api проксируется на http://localhost:8080
```

Требуется запущенный backend (см. корневой README) или БД + `./gradlew bootRun`.

## Сборка

```bash
npm run build    # проверка типов (tsc -b) + production-сборка в dist/
npm run lint
```

Прод-сборка используется в Docker (nginx отдаёт `dist/` и проксирует `/api` — см. `Dockerfile` и `deploy/nginx.conf`).
