package com.bugtracker.api.dto;

import com.bugtracker.api.validation.ValidDeadline;

import java.time.LocalDateTime;

/**
 * Назначение дедлайна: тимлид или автор-тестировщик; null — снять дедлайн.
 * Допустимый срок — не раньше 2000 года (решение №25).
 */
public record DeadlineDto(
        @ValidDeadline
        LocalDateTime deadline
) {
}
