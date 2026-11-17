package com.bugtracker.api.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/** Проект в ответах API. */
public record ProjectDto(
        UUID id,
        String title,
        String description,
        LocalDateTime createdAt
) {
}
