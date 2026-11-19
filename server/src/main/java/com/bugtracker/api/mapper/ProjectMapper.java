package com.bugtracker.api.mapper;

import com.bugtracker.api.dto.ProjectDto;
import com.bugtracker.domain.Project;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Маппинг Project в DTO. Реализация генерируется MapStruct;
 * componentModel=spring — маппер доступен как Spring-бин.
 * Счётчики тикетов и участников передаются отдельными параметрами:
 * они считаются запросами, а не хранятся в сущности.
 */
@Mapper(componentModel = "spring")
public interface ProjectMapper {

    @Mapping(target = "ticketCount", source = "ticketCount")
    @Mapping(target = "memberCount", source = "memberCount")
    ProjectDto toDto(Project project, long ticketCount, long memberCount);
}
