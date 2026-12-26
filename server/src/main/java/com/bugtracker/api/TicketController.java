package com.bugtracker.api;

import com.bugtracker.api.dto.AssignDeveloperDto;
import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.DeadlineDto;
import com.bugtracker.api.dto.FixRecordDto;
import com.bugtracker.api.dto.PriorityDto;
import com.bugtracker.api.dto.SubmitReviewDto;
import com.bugtracker.api.dto.TesterCommentDto;
import com.bugtracker.api.dto.TicketDto;
import com.bugtracker.api.dto.UpdateTicketDto;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;
import com.bugtracker.service.TicketLifecycleService;
import com.bugtracker.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST API тикетов: CRUD (сценарии 3, 6, 7) и экшн-эндпоинты жизненного цикла
 * (промт 04): взять в работу, передать на проверку, вернуть, закрыть, назначить
 * ответственного, дедлайн и приоритет (тимлид). Статусы меняются только
 * через сервис — прямых PUT со статусом нет.
 */
@RestController
public class TicketController {

    private final TicketService ticketService;
    private final TicketLifecycleService lifecycleService;

    public TicketController(TicketService ticketService, TicketLifecycleService lifecycleService) {
        this.ticketService = ticketService;
        this.lifecycleService = lifecycleService;
    }

    @GetMapping("/projects/{projectId}/tickets")
    public List<TicketDto> list(@PathVariable UUID projectId,
                                @RequestParam(required = false) String query,
                                @RequestParam(required = false) List<TicketStatus> status,
                                @RequestParam(required = false) List<TicketPriority> priority,
                                @RequestParam(required = false) List<UUID> assignedId,
                                @RequestParam(required = false) String sort,
                                @RequestParam(required = false) String order) {
        return ticketService.list(projectId, query, status, priority, assignedId, sort, order);
    }

    @PostMapping("/projects/{projectId}/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDto create(@PathVariable UUID projectId, @Valid @RequestBody CreateTicketDto dto) {
        return ticketService.create(projectId, dto);
    }

    @GetMapping("/tickets/{ticketId}")
    public TicketDto get(@PathVariable UUID ticketId) {
        return ticketService.get(ticketId);
    }

    /** История записей исправлений (блок «Фиксация исправлений» карточки, СП-2). */
    @GetMapping("/tickets/{ticketId}/fix-records")
    public List<FixRecordDto> fixRecords(@PathVariable UUID ticketId) {
        return ticketService.getFixRecords(ticketId);
    }

    @PutMapping("/tickets/{ticketId}")
    public TicketDto update(@PathVariable UUID ticketId, @Valid @RequestBody UpdateTicketDto dto) {
        return ticketService.update(ticketId, dto);
    }

    @DeleteMapping("/tickets/{ticketId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID ticketId) {
        ticketService.delete(ticketId);
    }

    // --- Экшн-эндпоинты жизненного цикла (автомат состояний, СП-2) ---

    /** Взять тикет в работу (сценарий 9): CREATED/RESOLVED/REOPENED → IN_PROGRESS. */
    @PostMapping("/tickets/{ticketId}/take")
    public TicketDto takeToWork(@PathVariable UUID ticketId) {
        return lifecycleService.takeToWork(ticketId);
    }

    /** Передать на проверку (сценарий 10): релиз и ссылки на коммиты обязательны. */
    @PostMapping("/tickets/{ticketId}/submit-review")
    public TicketDto submitForReview(@PathVariable UUID ticketId, @Valid @RequestBody SubmitReviewDto dto) {
        return lifecycleService.submitForReview(ticketId, dto);
    }

    /** Вернуть тикет (сценарий 8): комментарий необязателен (решение №1). */
    @PostMapping("/tickets/{ticketId}/reopen")
    public TicketDto reopen(@PathVariable UUID ticketId,
                            @RequestBody(required = false) TesterCommentDto dto) {
        return lifecycleService.reopen(ticketId, dto);
    }

    /** Закрыть тикет: автор-тестировщик из «Исправлен» либо тимлид из любого активного статуса. */
    @PostMapping("/tickets/{ticketId}/close")
    public TicketDto close(@PathVariable UUID ticketId,
                           @RequestBody(required = false) TesterCommentDto dto) {
        return lifecycleService.close(ticketId, dto);
    }

    /** Назначить ответственного (сценарий 5): тимлид; null — «Оставить пустым». */
    @PostMapping("/tickets/{ticketId}/assign")
    public TicketDto assign(@PathVariable UUID ticketId,
                            @RequestBody(required = false) AssignDeveloperDto dto) {
        return lifecycleService.assignDeveloper(ticketId, dto);
    }

    /**
     * «Назначить на себя» (кнопка карточки тикета, промт 07): разработчик
     * становится ответственным, статус не меняется.
     */
    @PostMapping("/tickets/{ticketId}/assign-self")
    public TicketDto assignSelf(@PathVariable UUID ticketId) {
        return lifecycleService.assignToSelf(ticketId);
    }

    /** Назначить дедлайн: тимлид или автор-тестировщик; null — снять. */
    @PostMapping("/tickets/{ticketId}/deadline")
    public TicketDto setDeadline(@PathVariable UUID ticketId, @Valid @RequestBody DeadlineDto dto) {
        return lifecycleService.setDeadline(ticketId, dto);
    }

    /** Изменить приоритет (матрица: тимлид). */
    @PostMapping("/tickets/{ticketId}/priority")
    public TicketDto setPriority(@PathVariable UUID ticketId, @Valid @RequestBody PriorityDto dto) {
        return lifecycleService.setPriority(ticketId, dto);
    }
}
