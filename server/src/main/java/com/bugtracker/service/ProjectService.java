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
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * CRUD проектов (сценарий 1): создатель проекта сразу становится
 * участником с ролью TEAM_LEAD.
 */
@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final CurrentUserResolver currentUserResolver;
    private final ProjectMapper projectMapper;

    public ProjectService(ProjectRepository projectRepository,
                          ProjectMemberRepository projectMemberRepository,
                          CurrentUserResolver currentUserResolver,
                          ProjectMapper projectMapper) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.currentUserResolver = currentUserResolver;
        this.projectMapper = projectMapper;
    }

    @Transactional(readOnly = true)
    public List<ProjectDto> list() {
        return projectRepository.findAll(Sort.by(Sort.Direction.ASC, "createdAt")).stream()
                .map(projectMapper::toDto)
                .toList();
    }

    @Transactional
    public ProjectDto create(CreateProjectDto dto, String currentUserNickname) {
        User creator = currentUserResolver.requireUser(currentUserNickname);
        Project project = Project.builder()
                .title(dto.title())
                .description(dto.description())
                .build();
        // saveAndFlush: чтобы @CreationTimestamp заполнил createdAt до маппинга в DTO.
        projectRepository.saveAndFlush(project);
        projectMemberRepository.save(ProjectMember.builder()
                .project(project)
                .user(creator)
                .roles(Set.of(ProjectRole.TEAM_LEAD))
                .build());
        return projectMapper.toDto(project);
    }

    @Transactional(readOnly = true)
    public ProjectDto get(UUID projectId) {
        return projectMapper.toDto(getProject(projectId));
    }

    @Transactional
    public ProjectDto update(UUID projectId, UpdateProjectDto dto) {
        Project project = getProject(projectId);
        project.setTitle(dto.title());
        project.setDescription(dto.description());
        return projectMapper.toDto(projectRepository.save(project));
    }

    @Transactional
    public void delete(UUID projectId) {
        projectRepository.delete(getProject(projectId));
    }

    Project getProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Проект не найден"));
    }
}
