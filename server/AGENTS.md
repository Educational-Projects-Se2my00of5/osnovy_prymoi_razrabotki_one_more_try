# server/ — REST API на Spring Boot

Читай корневой [AGENTS.md](../AGENTS.md) — правила там общие для всего репозитория.

## Стек

Java 21, Spring Boot 4.1, Gradle 9 (wrapper), PostgreSQL 16, Flyway, Spring Security.

## Структура пакетов

```
com.bugtracker
├── api/        — REST-контроллеры, DTO, мапперы, обработка ошибок
├── domain/     — JPA-сущности и enum (источник истины — диаграмма классов docs/diagrams/)
├── service/    — бизнес-логика: жизненный цикл бага, права ролей, дедлайны, файловое хранилище
├── repository/ — Spring Data JPA
└── config/     — Security (JWT), настройки хранилища и JWT
```

## Правила

- Контроллеры принимают и возвращают только DTO; маппинг DTO ↔ сущность явный.
- Изменения схемы — только через миграции Flyway, без ручного DDL.
- Статусы, приоритеты и роли — enum, не строки.
- Валидация входных данных — Bean Validation на DTO.
- Порт 8080, base path `/api`, конфигурация через env-переменные (см. `.env.example`).
- Профильных `application-*.yml` нет: окружения различаются только env-переменными, CORS не настраивается (в dev — прокси Vite, в prod — nginx, запросы same-origin).
- Тесты: минимум smoke-проверки API и критический сценарий жизненного цикла бага (Testcontainers + PostgreSQL 16).
