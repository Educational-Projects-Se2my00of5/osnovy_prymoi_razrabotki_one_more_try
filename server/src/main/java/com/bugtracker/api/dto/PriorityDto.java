package com.bugtracker.api.dto;

import com.bugtracker.domain.TicketPriority;
import jakarta.validation.constraints.NotNull;

/** Изменение приоритета (матрица: тимлид). */
public record PriorityDto(
        @NotNull(message = "Укажите приоритет")
        TicketPriority priority
) {
}
