package com.bugtracker.service;

import com.bugtracker.api.dto.AssignDeveloperDto;
import com.bugtracker.api.dto.DeadlineDto;
import com.bugtracker.api.dto.PriorityDto;
import com.bugtracker.api.dto.SubmitReviewDto;
import com.bugtracker.api.dto.TesterCommentDto;
import com.bugtracker.api.dto.TicketDto;
import com.bugtracker.api.error.BusinessException;
import com.bugtracker.api.mapper.TicketMapper;
import com.bugtracker.domain.FixRecord;
import com.bugtracker.domain.FixVerdict;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.Ticket;
import com.bugtracker.domain.TicketStatus;
import com.bugtracker.repository.FixRecordRepository;
import com.bugtracker.repository.ProjectMemberRepository;
import com.bugtracker.repository.TicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Жизненный цикл тикета по автомату состояний (docs/diagrams/03_состояния-тикета.md):
 * CREATED → IN_PROGRESS → RESOLVED → (REOPENED → IN_PROGRESS)* → CLOSED.
 * Каждый публичный метод — один разрешённый переход; нарушение предусловий
 * — 400/409 с текстами из сценариев (docs/diagrams/05_процессы.md, СП-2).
 */
@Service
public class TicketLifecycleService {

    private final TicketRepository ticketRepository;
    private final FixRecordRepository fixRecordRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TicketService ticketService;
    private final CurrentUserResolver currentUserResolver;
    private final TicketMapper ticketMapper;

    public TicketLifecycleService(TicketRepository ticketRepository,
                                  FixRecordRepository fixRecordRepository,
                                  ProjectMemberRepository projectMemberRepository,
                                  TicketService ticketService,
                                  CurrentUserResolver currentUserResolver,
                                  TicketMapper ticketMapper) {
        this.ticketRepository = ticketRepository;
        this.fixRecordRepository = fixRecordRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.ticketService = ticketService;
        this.currentUserResolver = currentUserResolver;
        this.ticketMapper = ticketMapper;
    }

    /**
     * Взять тикет в работу (сценарий 9): разработчик, статусы «Создан»/«Возвращён»;
     * исполнитель пуст или текущий (при пустом назначается текущий).
     * Из «Исправлен» забрать тикет обратно нельзя — сначала тестировщик возвращает
     * его в «Возвращён».
     */
    @Transactional
    public TicketDto takeToWork(UUID ticketId) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        ProjectMember developer = currentUserResolver.requireMember(ticket.getProject());
        if (!developer.hasRole(ProjectRole.DEVELOPER)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Взять тикет в работу может только разработчик");
        }
        UUID developerId = developer.getId();
        switch (ticket.getStatus()) {
            case CREATED, REOPENED -> {
                if (ticket.getAssigned() != null && !ticket.getAssigned().getId().equals(developerId)) {
                    throw new BusinessException(HttpStatus.CONFLICT, "Ответственный уже назначен другому разработчику");
                }
                // Guard «исполнитель пуст или == текущий»: при пустом — назначить текущего
                if (ticket.getAssigned() == null) {
                    ticket.setAssigned(developer);
                }
            }
            case RESOLVED -> throw new BusinessException(HttpStatus.CONFLICT,
                    "Тикет передан на проверку: дождитесь возврата тестировщиком");
            case IN_PROGRESS -> throw new BusinessException(HttpStatus.CONFLICT, "Тикет уже в работе");
            case CLOSED -> throw closedTicketError();
        }
        ticket.setStatus(TicketStatus.IN_PROGRESS);
        return toDto(ticketRepository.save(ticket));
    }

    /**
     * Передать на проверку (сценарий 10, СП-2 этап 1): назначенный исполнитель,
     * статус «В работе»; создаётся FixRecord (author = assigned, verdict = PENDING),
     * статус → «Исправлен». Все поля (релиз, ссылки, комментарий разработчика)
     * необязательны (решение №17); если ссылки указаны — проверяется формат http(s).
     */
    @Transactional
    public TicketDto submitForReview(UUID ticketId, SubmitReviewDto dto) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        ProjectMember current = currentUserResolver.requireMember(ticket.getProject());
        // «Передать на проверку может только назначенный исполнитель» (СП-2, шаги 5–7)
        if (!current.hasRole(ProjectRole.DEVELOPER)
                || ticket.getAssigned() == null
                || !ticket.getAssigned().getId().equals(current.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Передать на проверку может только назначенный исполнитель");
        }
        // СП-2, шаг 4: ticket.status == IN_PROGRESS; иные статусы — переход недоступен
        if (ticket.getStatus() != TicketStatus.IN_PROGRESS) {
            throw transitionError(ticket.getStatus());
        }
        List<String> commitLinks = dto.commitLinks() == null
                ? List.of()
                : dto.commitLinks().stream()
                .filter(link -> link != null && !link.isBlank())
                .map(String::trim)
                .toList();
        FixRecord record = FixRecord.builder()
                .ticket(ticket)
                .author(ticket.getAssigned())
                .release(normalizeText(dto.release()))
                .commitLinks(List.copyOf(commitLinks))
                .developerComment(normalizeText(dto.developerComment()))
                .verdict(FixVerdict.PENDING)
                .build();
        fixRecordRepository.saveAndFlush(record);
        ticket.setStatus(TicketStatus.RESOLVED);
        return toDto(ticketRepository.save(ticket));
    }

    /** Пустая строка/пробелы → null (необязательные текстовые поля, решение №17). */
    private String normalizeText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /**
     * Вернуть тикет (сценарий 8, СП-2 этап 2): только автор-тестировщик, статус
     * «Исправлен». Комментарий необязателен (решение №1). Эффект: последняя
     * FixRecord → verdict REJECTED, tester = автор, reviewedAt = now; статус → «Возвращён».
     */
    @Transactional
    public TicketDto reopen(UUID ticketId, TesterCommentDto dto) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        ProjectMember tester = requireTicketAuthor(ticket, "Вернуть тикет");
        requireStatus(ticket, TicketStatus.RESOLVED, "Вернуть можно только тикет в статусе «Исправлен»");
        FixRecord pending = requirePendingRecord(ticket);
        pending.setVerdict(FixVerdict.REJECTED);
        applyTesterVerdict(pending, tester, dto);
        ticket.setStatus(TicketStatus.REOPENED);
        return toDto(ticketRepository.save(ticket));
    }

    /**
     * Закрыть тикет. Две ветки автомата: «Исправлен → Закрыт» — автор-тестировщик
     * (верdict APPROVED, комментарий опционален); «Активный → Закрыт» — тимлид
     * из любого активного статуса, FixRecord может отсутствовать.
     */
    @Transactional
    public TicketDto close(UUID ticketId, TesterCommentDto dto) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        ProjectMember current = currentUserResolver.requireMember(ticket.getProject());
        // Автор-тестировщик закрывает свой «Исправлен» — вердикт в FixRecord
        boolean authorClose = ticket.getStatus() == TicketStatus.RESOLVED
                && current.hasRole(ProjectRole.TESTER)
                && ticket.getAuthor().getId().equals(current.getId());
        if (authorClose) {
            FixRecord pending = requirePendingRecord(ticket);
            pending.setVerdict(FixVerdict.APPROVED);
            applyTesterVerdict(pending, current, dto);
            ticket.setClosedAt(LocalDateTime.now());
            ticket.setStatus(TicketStatus.CLOSED);
            return toDto(ticketRepository.save(ticket));
        }
        return closeByTeamLead(ticket, current);
    }

    /** Закрытие тимлидом: из любого активного статуса, любой тикет; FixRecord может отсутствовать. */
    private TicketDto closeByTeamLead(Ticket ticket, ProjectMember lead) {
        if (!lead.hasRole(ProjectRole.TEAM_LEAD)) {
            throw new BusinessException(HttpStatus.FORBIDDEN,
                    "Закрыть тикет может тимлид (или его автор-тестировщик в статусе «Исправлен»)");
        }
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw closedTicketError();
        }
        ticket.setClosedAt(LocalDateTime.now());
        ticket.setStatus(TicketStatus.CLOSED);
        return toDto(ticketRepository.save(ticket));
    }

    /**
     * Назначить ответственного (сценарий 5): тимлид; выбор из участников с ролью
     * DEVELOPER; null — «Оставить пустым». Статус не меняется.
     */
    @Transactional
    public TicketDto assignDeveloper(UUID ticketId, AssignDeveloperDto dto) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        requireTeamLead(ticket, "Назначать ответственного может только тимлид");
        requireActive(ticket);
        UUID newAssignedId = dto == null ? null : dto.assignedId();
        if (newAssignedId == null) {
            // «Оставить пустым» — убрать ответственного, если был
            ticket.setAssigned(null);
            return toDto(ticketRepository.save(ticket));
        }
        ProjectMember member = projectMemberRepository.findById(newAssignedId)
                .filter(m -> m.getProject().getId().equals(ticket.getProject().getId()))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Участник не найден"));
        if (!member.hasRole(ProjectRole.DEVELOPER)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Ответственный должен быть участником проекта с ролью «Разработчик»");
        }
        ticket.setAssigned(member);
        return toDto(ticketRepository.save(ticket));
    }

    /**
     * «Назначить на себя» (промт 07): разработчик проекта становится ответственным,
     * статус не меняется (в отличие от «Взять в работу»). Если ответственный уже
     * назначен другому разработчику — 409; повторное назначение на себя идемпотентно.
     */
    @Transactional
    public TicketDto assignToSelf(UUID ticketId) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        ProjectMember developer = currentUserResolver.requireMember(ticket.getProject());
        if (!developer.hasRole(ProjectRole.DEVELOPER)) {
            throw new BusinessException(HttpStatus.FORBIDDEN,
                    "Назначить тикет на себя может только разработчик");
        }
        requireActive(ticket);
        if (ticket.getAssigned() != null && !ticket.getAssigned().getId().equals(developer.getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Ответственный уже назначен другому разработчику");
        }
        ticket.setAssigned(developer);
        return toDto(ticketRepository.save(ticket));
    }

    /**
     * Назначить дедлайн: тимлид или автор тикета (тестировщик); null — снять дедлайн.
     * Статус не меняется. Право тестировщика добавлено решением команды при
     * исправлении багов (матрица прав обновлена).
     */
    @Transactional
    public TicketDto setDeadline(UUID ticketId, DeadlineDto dto) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        ProjectMember current = currentUserResolver.requireMember(ticket.getProject());
        boolean authorTester = current.hasRole(ProjectRole.TESTER)
                && ticket.getAuthor().getId().equals(current.getId());
        if (!current.hasRole(ProjectRole.TEAM_LEAD) && !authorTester) {
            throw new BusinessException(HttpStatus.FORBIDDEN,
                    "Назначать срок может тимлид или автор тикета (тестировщик)");
        }
        requireActive(ticket);
        ticket.setDeadline(dto.deadline());
        return toDto(ticketRepository.save(ticket));
    }

    /** Изменить приоритет (матрица: тимлид). Статус не меняется. */
    @Transactional
    public TicketDto setPriority(UUID ticketId, PriorityDto dto) {
        Ticket ticket = ticketService.getTicketById(ticketId);
        requireTeamLead(ticket, "Изменить приоритет может только тимлид");
        requireActive(ticket);
        ticket.setPriority(dto.priority());
        return toDto(ticketRepository.save(ticket));
    }

    /** Автор-тестировщик тикета; иначе 403 (сценарии 8–9: «автор тикета»). */
    private ProjectMember requireTicketAuthor(Ticket ticket, String action) {
        ProjectMember current = currentUserResolver.requireMember(ticket.getProject());
        if (!current.hasRole(ProjectRole.TESTER)
                || !ticket.getAuthor().getId().equals(current.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, action + " может только его автор (тестировщик)");
        }
        return current;
    }

    /** Тимлид для действий по матрице (ответственный, дедлайн, приоритет). */
    private void requireTeamLead(Ticket ticket, String message) {
        ProjectMember current = currentUserResolver.requireMember(ticket.getProject());
        if (!current.hasRole(ProjectRole.TEAM_LEAD)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, message);
        }
    }

    /**
     * Запрет действий над закрытым тикетом: «Закрыт» — финальное состояние
     * автомата, переходы из него не определены. Для действий без смены статуса
     * (ответственный, дедлайн, приоритет) остальные активные статусы не ограничены.
     */
    private void requireActive(Ticket ticket) {
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw closedTicketError();
        }
    }

    private void requireStatus(Ticket ticket, TicketStatus expected, String message) {
        if (ticket.getStatus() != expected) {
            throw new BusinessException(HttpStatus.CONFLICT, message);
        }
    }

    /** Последняя запись исправления в статусе PENDING (инвариант статуса «Исправлен»). */
    private FixRecord requirePendingRecord(Ticket ticket) {
        return fixRecordRepository.findByTicket_IdOrderByCreatedAtAsc(ticket.getId()).reversed().stream()
                .filter(r -> r.getVerdict() == FixVerdict.PENDING)
                .findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT,
                        "Нет записи исправления, ожидающей проверки"));
    }

    /** Вердикт тестировщика: комментарий необязателен (решение №1), tester и reviewedAt обязательны. */
    private void applyTesterVerdict(FixRecord record, ProjectMember tester, TesterCommentDto dto) {
        record.setTester(tester);
        String comment = dto == null || dto.testerComment() == null ? null : dto.testerComment().trim();
        record.setTesterComment(comment == null || comment.isEmpty() ? null : comment);
        record.setReviewedAt(LocalDateTime.now());
    }

    private BusinessException closedTicketError() {
        return new BusinessException(HttpStatus.CONFLICT, "Тикет закрыт");
    }

    private BusinessException transitionError(TicketStatus status) {
        return new BusinessException(HttpStatus.CONFLICT, "Переход недоступен для статуса «" + status.getDisplayName() + "»");
    }

    private TicketDto toDto(Ticket ticket) {
        return ticketMapper.toDto(ticket,
                List.of(),
                fixRecordRepository.findByTicket_IdOrderByCreatedAtAsc(ticket.getId()));
    }
}
