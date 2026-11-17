package com.bugtracker.api.mapper;

import com.bugtracker.api.dto.ProjectDto;
import com.bugtracker.domain.Project;
import org.mapstruct.Mapper;

/**
 * Маппинг Project в DTO. Реализация генерируется MapStruct;
 * componentModel=spring — маппер доступен как Spring-бин.
 */
@Mapper(componentModel = "spring")
public interface ProjectMapper {

    ProjectDto toDto(Project project);
}
