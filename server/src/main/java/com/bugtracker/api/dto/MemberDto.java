package com.bugtracker.api.dto;

import com.bugtracker.domain.ProjectRole;

import java.util.Set;

/** Участник проекта в ответах API. */
public record MemberDto(
        java.util.UUID id,
        UserDto user,
        Set<ProjectRole> roles
) {
}
