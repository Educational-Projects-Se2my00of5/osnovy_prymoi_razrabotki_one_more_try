package com.bugtracker.domain;

/**
 * Вердикт тестировщика по записи исправления: PENDING — ожидает проверки,
 * затем APPROVED (тикет закрыт) или REJECTED (тикет возвращён).
 */
public enum FixVerdict {
    PENDING,
    APPROVED,
    REJECTED
}
