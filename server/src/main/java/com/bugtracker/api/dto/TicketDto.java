package com.bugtracker.api.dto;

import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Тикет в ответах API. Вместе с тикетом отдаются вложения (контракт СП-1)
 * и записи исправлений — блок «Фиксация исправлений» (контракт СП-2).
 */
public record TicketDto(
        UUID id,
        UUID projectId,
        Long number,
        String title,
        String description,
        LocalDateTime deadline,
        TicketStatus status,
        TicketPriority priority,
        LocalDateTime createdAt,
        LocalDateTime closedAt,
        TicketMemberDto author,
        TicketMemberDto assigned,
        List<AttachmentDto> attachments,
        List<FixRecordDto> fixRecords
) {
}
