package com.bugtracker.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Регистрация (решение №5: email, никнейм, пароль).
 * Пароль максимум 72 символа — ограничение BCrypt.
 */
public record RegisterDto(
        @NotBlank(message = "Заполните обязательные поля")
        @Email(message = "Некорректный email")
        @Size(max = 255, message = "Email слишком длинный (максимум 255 символов)")
        String email,
        @NotBlank(message = "Заполните обязательные поля")
        @Size(max = 255, message = "Никнейм слишком длинный (максимум 255 символов)")
        String nickname,
        @NotBlank(message = "Заполните обязательные поля")
        @Size(max = 72, message = "Пароль слишком длинный (максимум 72 символа)")
        String password
) {
}
