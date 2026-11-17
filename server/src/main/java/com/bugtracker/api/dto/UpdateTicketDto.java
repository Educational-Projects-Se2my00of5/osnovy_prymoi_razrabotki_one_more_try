package com.bugtracker.api.dto;

import com.bugtracker.domain.TicketPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Редактирование тикета (сценарий 7). Статус здесь не меняется:
 * переходы жизненного цикла появятся в промте 04.
 */
public record UpdateTicketDto(
        @NotBlank(message = "Заполните обязательные поля")
        @Size(max = 255, message = "Название слишком длинное (максимум 255 символов)")
        String title,
        @NotBlank(message = "Заполните обязательные поля")
        String description,
        @NotNull(message = "Заполните обязательные поля")
        TicketPriority priority
) {
}
