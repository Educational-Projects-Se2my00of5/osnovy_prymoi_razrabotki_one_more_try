package com.bugtracker.api.dto;

import java.time.LocalDateTime;

/** Назначение дедлайна (матрица: тимлид); null — снять дедлайн. */
public record DeadlineDto(
        LocalDateTime deadline
) {
}
