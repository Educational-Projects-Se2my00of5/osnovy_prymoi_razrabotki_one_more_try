package com.bugtracker.api.dto;

import com.bugtracker.domain.ProjectRole;

import java.util.Set;

/**
 * Участник проекта в ответах API. inProgressCount — число тикетов «В работе»,
 * назначенных на участника (колонка «В работе» таблицы участников, промт 07).
 */
public record MemberDto(
        java.util.UUID id,
        UserDto user,
        Set<ProjectRole> roles,
        long inProgressCount
) {
}
