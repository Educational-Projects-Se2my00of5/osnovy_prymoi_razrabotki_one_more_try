# server/ — REST API на Spring Boot

Читай корневой [AGENTS.md](../AGENTS.md) — правила там общие для всего репозитория.

## Стек

Java 21, Spring Boot 3.x, Gradle, PostgreSQL 16, Flyway, Spring Security.

## Планируемая структура пакетов

```
com.bugtracker
├── api/        — REST-контроллеры, DTO, обработка ошибок
├── domain/     — JPA-сущности и enum (источник истины — ER в docs/diagrams/)
├── service/    — бизнес-логика: жизненный цикл бага, права ролей, дедлайны
├── repository/ — Spring Data JPA
└── config/     — Security, CORS, профили dev/prod
```

## Правила

- Контроллеры принимают и возвращают только DTO; маппинг DTO ↔ сущность явный.
- Изменения схемы — только через миграции Flyway, без ручного DDL.
- Статусы, приоритеты и роли — enum, не строки.
- Валидация входных данных — Bean Validation на DTO.
- Порт 8080, base path `/api`, конфигурация через env-переменные (см. `.env.example`).
- Тесты: минимум smoke-проверки API и критический сценарий жизненного цикла бага.
