package com.bugtracker.api.dto;

import com.bugtracker.domain.TicketPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Создание тикета (сценарий 6 и СП-1: title, description, priority обязательны). */
public record CreateTicketDto(
        @NotBlank(message = "Заполните обязательные поля")
        @Size(max = 255, message = "Название слишком длинное (максимум 255 символов)")
        String title,
        @NotBlank(message = "Заполните обязательные поля")
        String description,
        @NotNull(message = "Заполните обязательные поля")
        TicketPriority priority
) {
}
