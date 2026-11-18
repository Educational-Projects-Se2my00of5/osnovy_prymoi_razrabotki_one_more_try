package com.bugtracker.domain;

/**
 * Статусы жизненного цикла тикета по автомату состояний
 * (docs/diagrams/03_состояния-тикета.md):
 * CREATED -> IN_PROGRESS -> RESOLVED -> REOPENED -> IN_PROGRESS -> ... -> CLOSED.
 */
public enum TicketStatus {
    CREATED,
    IN_PROGRESS,
    RESOLVED,
    REOPENED,
    CLOSED;

    /** Название статуса из диаграмм — для сообщений об ошибках переходов. */
    public String getDisplayName() {
        return switch (this) {
            case CREATED -> "Создан";
            case IN_PROGRESS -> "В работе";
            case RESOLVED -> "Исправлен";
            case REOPENED -> "Возвращён";
            case CLOSED -> "Закрыт";
        };
    }
}
