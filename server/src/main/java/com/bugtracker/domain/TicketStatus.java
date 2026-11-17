package com.bugtracker.domain;

/**
 * Lifecycle states of a ticket, per the state machine (docs/diagrams/03_состояния-тикета.md).
 * CREATED -> IN_PROGRESS -> RESOLVED -> REOPENED -> IN_PROGRESS -> ... -> CLOSED.
 */
public enum TicketStatus {
    CREATED,
    IN_PROGRESS,
    RESOLVED,
    REOPENED,
    CLOSED
}
