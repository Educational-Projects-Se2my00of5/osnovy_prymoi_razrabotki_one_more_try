package com.bugtracker.service;

import com.bugtracker.api.dto.AttachmentDto;
import com.bugtracker.api.error.BusinessException;
import com.bugtracker.api.mapper.TicketMapper;
import com.bugtracker.domain.Attachment;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.Ticket;
import com.bugtracker.repository.AttachmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Вложения тикета (extend «Прикрепить файлы» из СП-1). Файлы опциональны
 * и добавляются при создании/редактировании тикета.
 */
@Service
public class AttachmentService {

    private final AttachmentRepository attachmentRepository;
    private final FileStorage fileStorage;
    private final TicketService ticketService;
    private final CurrentUserResolver currentUserResolver;
    private final TicketMapper ticketMapper;

    public AttachmentService(AttachmentRepository attachmentRepository,
                             FileStorage fileStorage,
                             TicketService ticketService,
                             CurrentUserResolver currentUserResolver,
                             TicketMapper ticketMapper) {
        this.attachmentRepository = attachmentRepository;
        this.fileStorage = fileStorage;
        this.ticketService = ticketService;
        this.currentUserResolver = currentUserResolver;
        this.ticketMapper = ticketMapper;
    }

    @Transactional(readOnly = true)
    public List<AttachmentDto> list(UUID ticketId) {
        ticketService.getTicketIdIfExists(ticketId);
        return attachmentRepository.findByTicket_IdOrderByCreatedAtAsc(ticketId).stream()
                .map(ticketMapper::toDto)
                .toList();
    }

    /** Загрузка файлов; пустой список файлов считается допустимым (файлы опциональны). */
    @Transactional
    public List<AttachmentDto> upload(UUID ticketId, List<MultipartFile> files, String currentUserNickname) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        ProjectMember uploader = currentUserResolver.requireMember(ticket.getProject(), currentUserNickname);
        List<AttachmentDto> created = new ArrayList<>();
        if (files == null) {
            return created;
        }
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            FileStorage.StoredFile stored = fileStorage.store(file);
            String originalName = file.getOriginalFilename();
            Attachment attachment = Attachment.builder()
                    .ticket(ticket)
                    .uploadedBy(uploader.getId())
                    .fileUrl(stored.url())
                    .fileName(StringUtils.hasText(originalName) ? originalName : stored.storedName())
                    .fileSize(file.getSize())
                    .build();
            // saveAndFlush: чтобы @CreationTimestamp заполнил createdAt до маппинга в DTO.
            created.add(ticketMapper.toDto(attachmentRepository.saveAndFlush(attachment)));
        }
        return created;
    }
}
