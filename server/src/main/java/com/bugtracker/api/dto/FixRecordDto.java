package com.bugtracker.api.dto;

import com.bugtracker.domain.FixVerdict;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Запись исправления (класс FixRecord): релиз, ссылки на коммиты/MR,
 * комментарий разработчика, вердикт тестировщика и его комментарий.
 * Блок «Фиксация исправлений» в карточке тикета (СП-2, шаг 13).
 */
public record FixRecordDto(
        UUID id,
        String release,
        List<String> commitLinks,
        String developerComment,
        FixVerdict verdict,
        String testerComment,
        LocalDateTime createdAt,
        LocalDateTime reviewedAt,
        TicketMemberDto author,
        TicketMemberDto tester
) {
}
