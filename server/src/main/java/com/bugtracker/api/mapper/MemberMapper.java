package com.bugtracker.api.mapper;

import com.bugtracker.api.dto.MemberDto;
import com.bugtracker.api.dto.UserDto;
import com.bugtracker.domain.ProjectMember;

import java.util.Set;

/** Явный маппинг ProjectMember в DTO. */
public final class MemberMapper {

    private MemberMapper() {
    }

    public static MemberDto toDto(ProjectMember member) {
        return new MemberDto(
                member.getId(),
                new UserDto(member.getUser().getId(), member.getUser().getNickname(), member.getUser().getEmail()),
                Set.copyOf(member.getRoles()));
    }
}
