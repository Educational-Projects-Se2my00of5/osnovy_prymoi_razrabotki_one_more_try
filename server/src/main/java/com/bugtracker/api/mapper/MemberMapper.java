package com.bugtracker.api.mapper;

import com.bugtracker.api.dto.MemberDto;
import com.bugtracker.api.dto.UserDto;
import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.User;
import org.mapstruct.Mapper;

/**
 * Маппинг ProjectMember в DTO. Реализация генерируется MapStruct;
 * вложенный User маппится методом toUserDto.
 */
@Mapper(componentModel = "spring")
public interface MemberMapper {

    MemberDto toDto(ProjectMember member);

    /** Вложенный маппинг пользователя (генератор вызывает его для MemberDto.user). */
    UserDto toUserDto(User user);
}
