package com.bugtracker.api.dto;

import java.util.UUID;

/** Публичные данные пользователя (без пароля). */
public record UserDto(
        UUID id,
        String nickname,
        String email
) {
}
