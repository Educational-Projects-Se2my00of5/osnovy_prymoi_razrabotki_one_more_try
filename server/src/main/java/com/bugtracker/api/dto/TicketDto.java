package com.bugtracker.api.dto;

import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Тикет в ответах API. Вместе с тикетом отдаётся список вложений (контракт СП-1). */
public record TicketDto(
        UUID id,
        UUID projectId,
        String title,
        String description,
        LocalDateTime deadline,
        TicketStatus status,
        TicketPriority priority,
        LocalDateTime createdAt,
        LocalDateTime closedAt,
        TicketMemberDto author,
        TicketMemberDto assigned,
        List<AttachmentDto> attachments
) {
}
