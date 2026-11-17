package com.bugtracker.domain;

/**
 * Роли проекта. Роли существуют только внутри проекта (ProjectMember.roles),
 * глобальных ролей нет.
 */
public enum ProjectRole {
    TEAM_LEAD,
    TESTER,
    DEVELOPER
}
