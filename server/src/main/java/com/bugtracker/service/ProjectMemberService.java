package com.bugtracker.service;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.MemberDto;
import com.bugtracker.api.dto.UpdateMemberRolesDto;
import com.bugtracker.api.error.BusinessException;
import com.bugtracker.api.mapper.MemberMapper;
import com.bugtracker.domain.Project;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.TicketStatus;
import com.bugtracker.domain.User;
import com.bugtracker.repository.ProjectMemberRepository;
import com.bugtracker.repository.TicketRepository;
import com.bugtracker.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Управление участниками и ролями (сценарий 4):
 * добавление по email, изменение ролей, удаление; последний тимлид защищён.
 * В DTO отдаётся число назначенных тикетов «В работе» (макет участников промта 07).
 */
@Service
public class ProjectMemberService {

    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;
    private final ProjectService projectService;
    private final MemberMapper memberMapper;
    private final CurrentUserResolver currentUserResolver;

    public ProjectMemberService(ProjectMemberRepository projectMemberRepository,
                                UserRepository userRepository,
                                TicketRepository ticketRepository,
                                ProjectService projectService,
                                MemberMapper memberMapper,
                                CurrentUserResolver currentUserResolver) {
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
        this.projectService = projectService;
        this.memberMapper = memberMapper;
        this.currentUserResolver = currentUserResolver;
    }

    @Transactional(readOnly = true)
    public List<MemberDto> list(UUID projectId) {
        Project project = projectService.getProject(projectId);
        // Просмотр участников — только участники проекта
        currentUserResolver.requireMember(project);
        // Счётчики «В работе» по всем участникам — одним групповым запросом.
        Map<UUID, Long> inProgressCounts = ticketRepository
                .countByMemberAndStatus(projectId, TicketStatus.IN_PROGRESS).stream()
                .collect(Collectors.toMap(TicketRepository.MemberTicketCount::getMemberId,
                        TicketRepository.MemberTicketCount::getTotal));
        return projectMemberRepository.findByProject_Id(projectId).stream()
                .sorted(Comparator.comparing(m -> m.getUser().getNickname(), String.CASE_INSENSITIVE_ORDER))
                .map(member -> memberMapper.toDto(member,
                        inProgressCounts.getOrDefault(member.getId(), 0L)))
                .toList();
    }

    @Transactional
    public MemberDto add(UUID projectId, AddMemberDto dto) {
        Project project = projectService.getProject(projectId);
        requireTeamLead(project);
        if (dto.roles() == null || dto.roles().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Роли не выбраны");
        }
        User user = userRepository.findByEmail(dto.email())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,
                        "Пользователь с таким email не найден"));
        if (projectMemberRepository.existsByProject_IdAndUser_Id(project.getId(), user.getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Пользователь уже является участником проекта");
        }
        ProjectMember member = ProjectMember.builder()
                .project(project)
                .user(user)
                .roles(new HashSet<>(dto.roles()))
                .build();
        return memberMapper.toDto(projectMemberRepository.save(member), 0);
    }

    @Transactional
    public MemberDto updateRoles(UUID projectId, UUID memberId, UpdateMemberRolesDto dto) {
        ProjectMember member = getMember(projectId, memberId);
        requireTeamLead(member.getProject());
        if (dto.roles() == null || dto.roles().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Роли не выбраны");
        }
        Set<ProjectRole> newRoles = new HashSet<>(dto.roles());
        if (member.hasRole(ProjectRole.TEAM_LEAD)
                && !newRoles.contains(ProjectRole.TEAM_LEAD)
                && isLastTeamLead(projectId, member)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "В проекте должен остаться хотя бы один тимлид");
        }
        // Тикет без автора-тестировщика сломан: снять роль TESTER можно только без открытых авторских тикетов.
        if (member.hasRole(ProjectRole.TESTER)
                && !newRoles.contains(ProjectRole.TESTER)
                && ticketRepository.countByAuthor_IdAndStatusNot(member.getId(), TicketStatus.CLOSED) > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Нельзя снять роль тестировщика: у участника есть незакрытые тикеты");
        }
        boolean losesDeveloper = member.hasRole(ProjectRole.DEVELOPER)
                && !newRoles.contains(ProjectRole.DEVELOPER);
        member.setRoles(newRoles);
        ProjectMember saved = projectMemberRepository.save(member);
        if (losesDeveloper) {
            // Потеря роли DEVELOPER: тикеты теряют ответственного, «В работе» возвращается в «Создан».
            ticketRepository.resetInProgressAssignedTo(member.getId(),
                    TicketStatus.CREATED, TicketStatus.IN_PROGRESS);
            ticketRepository.clearAssignedTo(member.getId());
        }
        long inProgressCount = ticketRepository
                .countByAssigned_IdAndStatus(saved.getId(), TicketStatus.IN_PROGRESS);
        return memberMapper.toDto(saved, inProgressCount);
    }

    @Transactional
    public void delete(UUID projectId, UUID memberId) {
        ProjectMember member = getMember(projectId, memberId);
        ProjectMember current = currentUserResolver.requireMember(member.getProject());
        boolean selfDelete = current.getId().equals(member.getId());
        // Управлять участниками — тимлид; удалить себя можно любым участником (решение №6)
        if (!current.hasRole(ProjectRole.TEAM_LEAD) && !selfDelete) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Управлять участниками может только тимлид");
        }
        if (isLastTeamLead(projectId, member)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Нельзя удалить последнего тимлида проекта");
        }
        // Если у участника есть тикеты, FK author_id вернёт нарушение целостности - 409.
        projectMemberRepository.delete(member);
    }

    ProjectMember getMember(UUID projectId, UUID memberId) {
        projectService.getProject(projectId);
        return projectMemberRepository.findById(memberId)
                .filter(m -> m.getProject().getId().equals(projectId))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Участник не найден"));
    }

    /** Управление участниками и ролями — право тимлида (матрица, сценарий 4). */
    private void requireTeamLead(Project project) {
        ProjectMember current = currentUserResolver.requireMember(project);
        if (!current.hasRole(ProjectRole.TEAM_LEAD)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Управлять участниками может только тимлид");
        }
    }

    private boolean isLastTeamLead(UUID projectId, ProjectMember member) {
        if (!member.hasRole(ProjectRole.TEAM_LEAD)) {
            return false;
        }
        return projectMemberRepository.countByProjectIdAndRole(projectId, ProjectRole.TEAM_LEAD) <= 1;
    }
}
