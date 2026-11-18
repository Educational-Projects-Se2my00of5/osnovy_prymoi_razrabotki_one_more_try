package com.bugtracker.service;

import com.bugtracker.api.error.BusinessException;
import com.bugtracker.domain.Project;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.User;
import com.bugtracker.repository.ProjectMemberRepository;
import com.bugtracker.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Резолвер текущего пользователя и его участия в проекте.
 * С промта 03 пользователь берётся из JWT-principal (subject = идентификатор
 * пользователя), логика «пользователь -> участник проекта» сохранена с промта 02.
 */
@Component
public class CurrentUserResolver {

    private final UserRepository userRepository;
    private final ProjectMemberRepository projectMemberRepository;

    public CurrentUserResolver(UserRepository userRepository, ProjectMemberRepository projectMemberRepository) {
        this.userRepository = userRepository;
        this.projectMemberRepository = projectMemberRepository;
    }

    /** Текущий пользователь по JWT; токена в контексте нет — 401. */
    public User requireUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Требуется авторизация");
        }
        return userRepository.findById(UUID.fromString(jwt.getSubject()))
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "Пользователь не найден"));
    }

    /** Участие текущего пользователя в проекте; не участник — 403. */
    public ProjectMember requireMember(Project project) {
        User user = requireUser();
        return projectMemberRepository.findByProject_IdAndUser_Id(project.getId(), user.getId())
                .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN,
                        "Текущий пользователь не является участником проекта"));
    }
}
