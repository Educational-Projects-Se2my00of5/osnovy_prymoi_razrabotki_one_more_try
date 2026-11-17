package com.bugtracker.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Редактирование проекта. */
public record UpdateProjectDto(
        @NotBlank(message = "Заполните обязательные поля")
        @Size(max = 255, message = "Название слишком длинное (максимум 255 символов)")
        String title,
        @Size(max = 10000, message = "Описание слишком длинное (максимум 10000 символов)")
        String description
) {
}
