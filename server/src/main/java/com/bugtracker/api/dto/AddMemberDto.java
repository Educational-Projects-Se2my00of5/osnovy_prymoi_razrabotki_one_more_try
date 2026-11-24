package com.bugtracker.api.dto;

import com.bugtracker.domain.ProjectRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Добавление участника по email (сценарий 4). */
public record AddMemberDto(
        @NotBlank(message = "Укажите email")
        @Email(message = "Некорректный email")
        @Size(max = 255, message = "Email слишком длинный (максимум 255 символов)")
        String email,
        @NotEmpty(message = "Роли не выбраны")
        Set<ProjectRole> roles
) {
}
