package com.bugtracker.api.mapper;

import com.bugtracker.api.dto.AttachmentDto;
import com.bugtracker.api.dto.TicketDto;
import com.bugtracker.api.dto.TicketMemberDto;
import com.bugtracker.domain.Attachment;
import com.bugtracker.domain.Ticket;

import java.util.List;

/** Явный маппинг Ticket и Attachment в DTO. */
public final class TicketMapper {

    private TicketMapper() {
    }

    public static TicketDto toDto(Ticket ticket, List<Attachment> attachments) {
        return new TicketDto(
                ticket.getId(),
                ticket.getProject().getId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getDeadline(),
                ticket.getStatus(),
                ticket.getPriority(),
                ticket.getCreatedAt(),
                ticket.getClosedAt(),
                memberRef(ticket.getAuthor()),
                memberRefOrNull(ticket.getAssigned()),
                attachments.stream().map(TicketMapper::toDto).toList());
    }

    public static AttachmentDto toDto(Attachment attachment) {
        return new AttachmentDto(
                attachment.getId(),
                attachment.getFileName(),
                attachment.getFileSize(),
                attachment.getFileUrl(),
                attachment.getUploadedBy(),
                attachment.getCreatedAt());
    }

    private static TicketMemberDto memberRef(com.bugtracker.domain.ProjectMember member) {
        return new TicketMemberDto(member.getId(), member.getUser().getNickname());
    }

    private static TicketMemberDto memberRefOrNull(com.bugtracker.domain.ProjectMember member) {
        return member == null ? null : memberRef(member);
    }
}
