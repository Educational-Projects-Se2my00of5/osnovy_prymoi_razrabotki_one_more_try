package com.bugtracker.api.dto;

import java.util.UUID;

/**
 * Назначение ответственного (сценарий 5): идентификатор участника
 * с ролью DEVELOPER; null — «Оставить пустым».
 */
public record AssignDeveloperDto(
        UUID assignedId
) {
}
