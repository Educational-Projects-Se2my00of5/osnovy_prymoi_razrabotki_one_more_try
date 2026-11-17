package com.bugtracker.api;

import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.TicketDto;
import com.bugtracker.api.dto.UpdateTicketDto;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.service.CurrentUserResolver;
import com.bugtracker.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST API тикетов: список с фильтрацией/сортировкой (сценарий 3),
 * создание (сценарий 6 и СП-1), карточка, редактирование (сценарий 7), удаление.
 * Статусы не меняются - жизненный цикл появится в промте 04.
 */
@RestController
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping("/projects/{projectId}/tickets")
    public List<TicketDto> list(@PathVariable UUID projectId,
                                @RequestParam(required = false) String query,
                                @RequestParam(required = false) TicketPriority priority,
                                @RequestParam(required = false) UUID assignedId,
                                @RequestParam(required = false) String sort,
                                @RequestParam(required = false) String order) {
        return ticketService.list(projectId, query, priority, assignedId, sort, order);
    }

    @PostMapping("/projects/{projectId}/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDto create(@PathVariable UUID projectId, @Valid @RequestBody CreateTicketDto dto,
                            @RequestHeader(value = CurrentUserResolver.CURRENT_USER_HEADER, required = false)
                            String currentUser) {
        return ticketService.create(projectId, dto, currentUser);
    }

    @GetMapping("/tickets/{ticketId}")
    public TicketDto get(@PathVariable UUID ticketId) {
        return ticketService.get(ticketId);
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
}
