package com.bugtracker.api.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/** Вложение (файл) тикета в ответах API. */
public record AttachmentDto(
        UUID id,
        String fileName,
        Long fileSize,
        String fileUrl,
        UUID uploadedBy,
        LocalDateTime createdAt
) {
}
