package com.bugtracker.api.dto;

import jakarta.validation.constraints.NotBlank;

/** Вход по email и паролю (аутентификация по email — модель User). */
public record LoginDto(
        @NotBlank(message = "Заполните обязательные поля")
        String email,
        @NotBlank(message = "Заполните обязательные поля")
        String password
) {
}
