package com.bugtracker.api.dto;

import com.bugtracker.api.validation.ValidDeadline;

import java.time.LocalDateTime;

/**
 * Назначение дедлайна: тимлид или автор-тестировщик; null — снять дедлайн.
 * Допустимый диапазон — 2000–2100 год (решение №25).
 */
public record DeadlineDto(
        @ValidDeadline
        LocalDateTime deadline
) {
}
