package com.bugtracker.api.dto;

/** Ответ на вход: JWT-токен и публичные данные пользователя. */
public record AuthResponseDto(
        String token,
        UserDto user
) {
}
