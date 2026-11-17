package com.bugtracker.service;

import com.bugtracker.api.error.BusinessException;
import com.bugtracker.domain.Project;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.User;
import com.bugtracker.repository.ProjectMemberRepository;
import com.bugtracker.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * ВРЕМЕННЫЙ резолвер текущего пользователя для структурного CRUD (промт 02):
 * до появления JWT-авторизации (промт 03) «текущий пользователь» передаётся
 * заголовком X-Current-User (никнейм). В промте 03 источник сменится на JWT-principal,
 * логика же «пользователь -> участник проекта» останется той же.
 */
@Component
public class CurrentUserResolver {

    /** Временный заголовок с никнеймом текущего пользователя. */
    public static final String CURRENT_USER_HEADER = "X-Current-User";

    private final UserRepository userRepository;
    private final ProjectMemberRepository projectMemberRepository;

    public CurrentUserResolver(UserRepository userRepository, ProjectMemberRepository projectMemberRepository) {
        this.userRepository = userRepository;
        this.projectMemberRepository = projectMemberRepository;
    }

    /** Текущий пользователь по заголовку; отсутствие заголовка - 400. */
    public User requireUser(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Не указан текущий пользователь (заголовок " + CURRENT_USER_HEADER + ")");
        }
        return userRepository.findByNickname(headerValue.trim())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Пользователь не найден"));
    }

    /** Участие текущего пользователя в проекте; не участник - 403. */
    public ProjectMember requireMember(Project project, String headerValue) {
        User user = requireUser(headerValue);
        return projectMemberRepository.findByProject_IdAndUser_Id(project.getId(), user.getId())
                .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN,
                        "Текущий пользователь не является участником проекта"));
    }
}
