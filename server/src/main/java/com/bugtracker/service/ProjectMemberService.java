package com.bugtracker.service;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.MemberDto;
import com.bugtracker.api.dto.UpdateMemberRolesDto;
import com.bugtracker.api.error.BusinessException;
import com.bugtracker.api.mapper.MemberMapper;
import com.bugtracker.domain.Project;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.User;
import com.bugtracker.repository.ProjectMemberRepository;
import com.bugtracker.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Управление участниками и ролями (сценарий 4):
 * добавление по логину, изменение ролей, удаление; последний тимлид защищён.
 */
@Service
public class ProjectMemberService {

    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final ProjectService projectService;
    private final MemberMapper memberMapper;

    public ProjectMemberService(ProjectMemberRepository projectMemberRepository,
                                UserRepository userRepository,
                                ProjectService projectService,
                                MemberMapper memberMapper) {
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.projectService = projectService;
        this.memberMapper = memberMapper;
    }

    @Transactional(readOnly = true)
    public List<MemberDto> list(UUID projectId) {
        projectService.getProject(projectId);
        return projectMemberRepository.findByProject_Id(projectId).stream()
                .sorted(Comparator.comparing(m -> m.getUser().getNickname(), String.CASE_INSENSITIVE_ORDER))
                .map(memberMapper::toDto)
                .toList();
    }

    @Transactional
    public MemberDto add(UUID projectId, AddMemberDto dto) {
        Project project = projectService.getProject(projectId);
        if (dto.roles() == null || dto.roles().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Роли не выбраны");
        }
        User user = userRepository.findByNickname(dto.nickname())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Пользователь не найден"));
        if (projectMemberRepository.existsByProject_IdAndUser_Id(project.getId(), user.getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Пользователь уже является участником проекта");
        }
        ProjectMember member = ProjectMember.builder()
                .project(project)
                .user(user)
                .roles(Set.copyOf(dto.roles()))
                .build();
        return memberMapper.toDto(projectMemberRepository.save(member));
    }

    @Transactional
    public MemberDto updateRoles(UUID projectId, UUID memberId, UpdateMemberRolesDto dto) {
        ProjectMember member = getMember(projectId, memberId);
        if (dto.roles() == null || dto.roles().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Роли не выбраны");
        }
        if (member.hasRole(ProjectRole.TEAM_LEAD)
                && !dto.roles().contains(ProjectRole.TEAM_LEAD)
                && isLastTeamLead(projectId, member)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "В проекте должен остаться хотя бы один тимлид");
        }
        member.setRoles(Set.copyOf(dto.roles()));
        return memberMapper.toDto(projectMemberRepository.save(member));
    }

    @Transactional
    public void delete(UUID projectId, UUID memberId) {
        ProjectMember member = getMember(projectId, memberId);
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

    private boolean isLastTeamLead(UUID projectId, ProjectMember member) {
        if (!member.hasRole(ProjectRole.TEAM_LEAD)) {
            return false;
        }
        return projectMemberRepository.countByProjectIdAndRole(projectId, ProjectRole.TEAM_LEAD) <= 1;
    }
}
