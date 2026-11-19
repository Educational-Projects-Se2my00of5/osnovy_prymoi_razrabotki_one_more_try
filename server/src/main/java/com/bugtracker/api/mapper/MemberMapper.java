package com.bugtracker.api.mapper;

import com.bugtracker.api.dto.MemberDto;
import com.bugtracker.api.dto.UserDto;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Маппинг ProjectMember в DTO. Реализация генерируется MapStruct;
 * вложенный User маппится методом toUserDto. Число тикетов «В работе»
 * считается запросом и передаётся отдельным параметром.
 */
@Mapper(componentModel = "spring")
public interface MemberMapper {

    @Mapping(target = "inProgressCount", source = "inProgressCount")
    MemberDto toDto(ProjectMember member, long inProgressCount);

    /** Вложенный маппинг пользователя (генератор вызывает его для MemberDto.user). */
    UserDto toUserDto(User user);
}
