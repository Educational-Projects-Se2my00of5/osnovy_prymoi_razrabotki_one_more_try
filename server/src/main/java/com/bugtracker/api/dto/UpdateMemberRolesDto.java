package com.bugtracker.api.dto;

import com.bugtracker.domain.ProjectRole;
import jakarta.validation.constraints.NotEmpty;

import java.util.Set;

/** Обновление набора ролей участника (сценарий 4: роль минимум одна). */
public record UpdateMemberRolesDto(
        @NotEmpty(message = "Роли не выбраны")
        Set<ProjectRole> roles
) {
}
