package com.bugtracker.api.mapper;

import com.bugtracker.api.dto.ProjectDto;
import com.bugtracker.domain.Project;

/** Явный маппинг Project в DTO. */
public final class ProjectMapper {

    private ProjectMapper() {
    }

    public static ProjectDto toDto(Project project) {
        return new ProjectDto(
                project.getId(),
                project.getTitle(),
                project.getDescription(),
                project.getCreatedAt());
    }
}
