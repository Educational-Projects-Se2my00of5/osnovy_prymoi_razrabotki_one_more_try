package com.bugtracker.api.dto;

import java.util.UUID;

/** Краткая ссылка на участника в тикете (автор / назначенный разработчик). */
public record TicketMemberDto(
        UUID memberId,
        String nickname
) {
}
