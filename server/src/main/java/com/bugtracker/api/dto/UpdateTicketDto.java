package com.bugtracker.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Редактирование тикета (сценарий 7): автор-тестировщик, статус ≠ «Закрыт».
 * Приоритет сюда не входит — по матрице его меняет только тимлид
 * (action-эндпоинт /priority, промт 04).
 */
public record UpdateTicketDto(
        @NotBlank(message = "Заполните обязательные поля")
        @Size(max = 255, message = "Название слишком длинное (максимум 255 символов)")
        String title,
        @NotBlank(message = "Заполните обязательные поля")
        String description
) {
}
