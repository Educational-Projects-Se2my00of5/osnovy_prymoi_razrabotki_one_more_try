package com.bugtracker.api;

import com.bugtracker.api.dto.AttachmentDto;
import com.bugtracker.service.AttachmentService;
import com.bugtracker.service.CurrentUserResolver;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * REST API вложений тикета (extend «Прикрепить файлы», СП-1).
 * Загрузка multipart, файлы опциональны.
 */
@RestController
@RequestMapping("/tickets/{ticketId}/attachments")
public class AttachmentController {

    private final AttachmentService attachmentService;

    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @GetMapping
    public List<AttachmentDto> list(@PathVariable UUID ticketId) {
        return attachmentService.list(ticketId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<AttachmentDto> upload(@PathVariable UUID ticketId,
                                      @RequestParam(value = "files", required = false) List<MultipartFile> files,
                                      @RequestHeader(value = CurrentUserResolver.CURRENT_USER_HEADER, required = false)
                                      String currentUser) {
        return attachmentService.upload(ticketId, files, currentUser);
    }
}
