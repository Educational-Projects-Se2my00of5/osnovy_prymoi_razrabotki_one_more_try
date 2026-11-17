package com.bugtracker.api.dto;

import com.bugtracker.domain.ProjectRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.Set;

/** Добавление участника по логину (сценарий 4). */
public record AddMemberDto(
        @NotBlank(message = "Заполните обязательные поля")
        String nickname,
        @NotEmpty(message = "Роли не выбраны")
        Set<ProjectRole> roles
) {
}
