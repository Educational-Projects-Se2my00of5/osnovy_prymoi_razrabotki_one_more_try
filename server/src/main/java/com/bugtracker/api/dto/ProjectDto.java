package com.bugtracker.api.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Проект в ответах API. ticketCount/memberCount — счётчики карточек списка
 * проектов и вкладок проекта (макеты промта 07).
 */
public record ProjectDto(
        UUID id,
        String title,
        String description,
        LocalDateTime createdAt,
        long ticketCount,
        long memberCount
) {
}
