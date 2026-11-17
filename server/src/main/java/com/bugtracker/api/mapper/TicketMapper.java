package com.bugtracker.api.mapper;

import com.bugtracker.api.dto.AttachmentDto;
import com.bugtracker.api.dto.TicketDto;
import com.bugtracker.api.dto.TicketMemberDto;
import com.bugtracker.domain.Attachment;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.Ticket;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * Маппинг Ticket и Attachment в DTO. assigned может быть пустым —
 * генератор сам делает null-check для вложенного маппинга участника.
 */
@Mapper(componentModel = "spring")
public interface TicketMapper {

    @Mapping(target = "projectId", source = "ticket.project.id")
    @Mapping(target = "author", source = "ticket.author")
    @Mapping(target = "assigned", source = "ticket.assigned")
    @Mapping(target = "attachments", source = "attachments")
    TicketDto toDto(Ticket ticket, List<Attachment> attachments);

    AttachmentDto toDto(Attachment attachment);

    /** Краткая ссылка на участника в тикете (генератор вызывает его для author/assigned). */
    @Mapping(target = "memberId", source = "id")
    @Mapping(target = "nickname", source = "user.nickname")
    TicketMemberDto toMemberDto(ProjectMember member);
}
