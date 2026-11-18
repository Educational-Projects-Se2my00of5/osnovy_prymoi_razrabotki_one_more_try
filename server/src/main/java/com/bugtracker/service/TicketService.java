package com.bugtracker.service;

import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.TicketDto;
import com.bugtracker.api.dto.UpdateTicketDto;
import com.bugtracker.api.error.BusinessException;
import com.bugtracker.api.mapper.TicketMapper;
import com.bugtracker.domain.Attachment;
import com.bugtracker.domain.Project;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.Ticket;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;
import com.bugtracker.repository.AttachmentRepository;
import com.bugtracker.repository.TicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Структурный CRUD тикетов. Жизненный цикл (статусы) появится в промте 04:
 * создание ставит статус CREATED, редактирование статус не меняет.
 */
@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final AttachmentRepository attachmentRepository;
    private final ProjectService projectService;
    private final CurrentUserResolver currentUserResolver;
    private final TicketMapper ticketMapper;

    public TicketService(TicketRepository ticketRepository,
                         AttachmentRepository attachmentRepository,
                         ProjectService projectService,
                         CurrentUserResolver currentUserResolver,
                         TicketMapper ticketMapper) {
        this.ticketRepository = ticketRepository;
        this.attachmentRepository = attachmentRepository;
        this.projectService = projectService;
        this.currentUserResolver = currentUserResolver;
        this.ticketMapper = ticketMapper;
    }

    @Transactional(readOnly = true)
    public List<TicketDto> list(UUID projectId, String query, TicketPriority priority,
                                UUID assignedMemberId, String sort, String order) {
        Project project = projectService.getProject(projectId);
        // Просмотр тикетов — только участники проекта
        currentUserResolver.requireMember(project);
        List<Ticket> tickets = ticketRepository
                .findAll(TicketSpecifications.forProject(project.getId(), query, priority, assignedMemberId));
        tickets = sortTickets(tickets, sort, order);
        return toDtosWithAttachments(tickets);
    }

    /** Сортировка в памяти: «приоритет» требует неалфавитного порядка (HIGH > MEDIUM > LOW). */
    private List<Ticket> sortTickets(List<Ticket> tickets, String sort, String order) {
        boolean desc = order != null && order.equalsIgnoreCase("desc");
        Comparator<Ticket> comparator;
        if (sort != null && sort.equalsIgnoreCase("priority")) {
            comparator = Comparator.comparing(Ticket::getPriority);
        } else {
            comparator = Comparator.comparing(Ticket::getCreatedAt);
        }
        return tickets.stream().sorted(desc ? comparator.reversed() : comparator).toList();
    }

    @Transactional(readOnly = true)
    public TicketDto get(UUID ticketId) {
        Ticket ticket = getTicket(ticketId);
        // Просмотр тикета — только участники проекта
        currentUserResolver.requireMember(ticket.getProject());
        return ticketMapper.toDto(ticket, attachmentRepository.findByTicket_IdOrderByCreatedAtAsc(ticketId));
    }

    @Transactional
    public TicketDto create(UUID projectId, CreateTicketDto dto) {
        Project project = projectService.getProject(projectId);
        ProjectMember author = currentUserResolver.requireMember(project);
        // СП-1, шаг 6: hasRole(ProjectRole.TESTER)
        if (!author.hasRole(ProjectRole.TESTER)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Создавать тикеты может только тестировщик");
        }
        Ticket ticket = Ticket.builder()
                .project(project)
                .title(dto.title())
                .description(dto.description())
                .priority(dto.priority())
                .status(TicketStatus.CREATED)
                .author(author)
                .build();
        // saveAndFlush: чтобы @CreationTimestamp заполнил createdAt до маппинга в DTO.
        return ticketMapper.toDto(ticketRepository.saveAndFlush(ticket), List.of());
    }

    @Transactional
    public TicketDto update(UUID ticketId, UpdateTicketDto dto) {
        Ticket ticket = getTicket(ticketId);
        ProjectMember current = currentUserResolver.requireMember(ticket.getProject());
        // Матрица: редактирование — тестировщик и автор тикета; статус-правила — промт 04
        if (!current.hasRole(ProjectRole.TESTER)
                || !ticket.getAuthor().getId().equals(current.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Редактировать тикет может только его автор (тестировщик)");
        }
        ticket.setTitle(dto.title());
        ticket.setDescription(dto.description());
        ticket.setPriority(dto.priority());
        return ticketMapper.toDto(ticketRepository.save(ticket),
                attachmentRepository.findByTicket_IdOrderByCreatedAtAsc(ticketId));
    }

    @Transactional
    public void delete(UUID ticketId) {
        Ticket ticket = getTicket(ticketId);
        ProjectMember current = currentUserResolver.requireMember(ticket.getProject());
        // Матрица: удаление тикета — тимлид
        if (!current.hasRole(ProjectRole.TEAM_LEAD)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Удалить тикет может только тимлид");
        }
        ticketRepository.delete(ticket);
    }

    private Ticket getTicket(UUID ticketId) {
        return ticketRepository.findById(ticketId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Тикет не найден"));
    }

    /** Тикет для вложений (внутри одной транзакции с сохранением). */
    Ticket getTicketById(UUID ticketId) {
        return getTicket(ticketId);
    }

    /** Маппинг списка тикетов с вложениями, вложения берутся одним запросом. */
    private List<TicketDto> toDtosWithAttachments(List<Ticket> tickets) {
        List<UUID> ticketIds = tickets.stream().map(Ticket::getId).toList();
        Map<UUID, List<Attachment>> byTicket = ticketIds.isEmpty()
                ? Map.of()
                : attachmentRepository.findByTicket_IdIn(ticketIds).stream()
                        .sorted(Comparator.comparing(Attachment::getCreatedAt))
                        .collect(Collectors.groupingBy(a -> a.getTicket().getId()));
        List<TicketDto> result = new ArrayList<>();
        for (Ticket ticket : tickets) {
            result.add(ticketMapper.toDto(ticket, byTicket.getOrDefault(ticket.getId(), List.of())));
        }
        return result;
    }
}
