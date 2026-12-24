package com.bugtracker.service;

import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.ProjectDto;
import com.bugtracker.api.dto.UpdateProjectDto;
import com.bugtracker.api.error.BusinessException;
import com.bugtracker.api.mapper.ProjectMapper;
import com.bugtracker.domain.Project;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.User;
import com.bugtracker.repository.ProjectMemberRepository;
import com.bugtracker.repository.ProjectRepository;
import com.bugtracker.repository.TicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * CRUD проектов (сценарий 1): создатель проекта сразу становится
 * участником с ролью TEAM_LEAD. В DTO отдаются счётчики тикетов и участников
 * для карточек списка проектов и вкладок (макеты промта 07).
 */
@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TicketRepository ticketRepository;
    private final CurrentUserResolver currentUserResolver;
    private final ProjectMapper projectMapper;

    public ProjectService(ProjectRepository projectRepository,
                          ProjectMemberRepository projectMemberRepository,
                          TicketRepository ticketRepository,
                          CurrentUserResolver currentUserResolver,
                          ProjectMapper projectMapper) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.ticketRepository = ticketRepository;
        this.currentUserResolver = currentUserResolver;
        this.projectMapper = projectMapper;
    }

    @Transactional(readOnly = true)
    public List<ProjectDto> list() {
        // Пользователь видит только проекты, участником которых он является.
        UUID userId = currentUserResolver.requireUser().getId();
        // Счётчики по проектам — двумя групповыми запросами вместо N+1.
        Map<UUID, Long> ticketCounts = ticketRepository.countTicketsByProject().stream()
                .collect(Collectors.toMap(TicketRepository.ProjectTicketCount::getProjectId,
                        TicketRepository.ProjectTicketCount::getTotal));
        Map<UUID, Long> memberCounts = projectMemberRepository.countMembersByProject().stream()
                .collect(Collectors.toMap(ProjectMemberRepository.ProjectMemberCount::getProjectId,
                        ProjectMemberRepository.ProjectMemberCount::getTotal));
        return projectRepository.findAllByMemberUserId(userId).stream()
                .map(project -> projectMapper.toDto(project,
                        ticketCounts.getOrDefault(project.getId(), 0L),
                        memberCounts.getOrDefault(project.getId(), 0L)))
                .toList();
    }

    @Transactional
    public ProjectDto create(CreateProjectDto dto) {
        User creator = currentUserResolver.requireUser();
        String title = dto.title().trim();
        requireUniqueTitle(title);
        Project project = Project.builder()
                .title(title)
                .description(dto.description())
                .build();
        // saveAndFlush: чтобы @CreationTimestamp заполнил createdAt до маппинга в DTO.
        projectRepository.saveAndFlush(project);
        projectMemberRepository.saveAndFlush(ProjectMember.builder()
                .project(project)
                .user(creator)
                .roles(Set.of(ProjectRole.TEAM_LEAD))
                .build());
        return toDto(project);
    }

    @Transactional(readOnly = true)
    public ProjectDto get(UUID projectId) {
        return toDto(getProject(projectId));
    }

    @Transactional
    public ProjectDto update(UUID projectId, UpdateProjectDto dto) {
        Project project = getProject(projectId);
        requireTeamLead(project);
        String title = dto.title().trim();
        if (projectRepository.existsByTitleIgnoreCaseAndIdNot(title, projectId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Проект с таким названием уже существует");
        }
        project.setTitle(title);
        project.setDescription(dto.description());
        return toDto(projectRepository.save(project));
    }

    @Transactional
    public void delete(UUID projectId) {
        getProject(projectId);
        // Роль проверяем запросом, не загружая сущность участника: managed
        // ProjectMember со ссылкой на удаляемый проект ломает flush Hibernate.
        UUID userId = currentUserResolver.requireUser().getId();
        if (!projectMemberRepository.hasProjectRole(projectId, userId, ProjectRole.TEAM_LEAD)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Управлять проектом может только тимлид");
        }
        projectRepository.deleteById(projectId);
    }

    Project getProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Проект не найден"));
    }

    private ProjectDto toDto(Project project) {
        return projectMapper.toDto(project,
                ticketRepository.countByProject_Id(project.getId()),
                projectMemberRepository.countByProject_Id(project.getId()));
    }

    /**
     * Управление проектом (редактирование/удаление) — тимлид. Право не описано
     * в матрице (сценариев правки проекта нет); решено по аналогии с управлением
     * участниками — уточнено в PR промта 03.
     */
    private void requireTeamLead(Project project) {
        ProjectMember current = currentUserResolver.requireMember(project);
        if (!current.hasRole(ProjectRole.TEAM_LEAD)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Управлять проектом может только тимлид");
        }
    }

    /** Название проекта уникально без учёта регистра (баг «Одинаковые названия проектов»). */
    private void requireUniqueTitle(String title) {
        if (projectRepository.existsByTitleIgnoreCase(title)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Проект с таким названием уже существует");
        }
    }
}
