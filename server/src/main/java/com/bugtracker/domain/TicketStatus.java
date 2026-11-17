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
    CLOSED
}
