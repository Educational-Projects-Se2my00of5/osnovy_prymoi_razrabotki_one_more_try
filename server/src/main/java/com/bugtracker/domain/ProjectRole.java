package com.bugtracker.domain;

/**
 * Project roles. Roles exist only inside a project (ProjectMember.roles), there are no global roles.
 */
public enum ProjectRole {
    TEAM_LEAD,
    TESTER,
    DEVELOPER
}
