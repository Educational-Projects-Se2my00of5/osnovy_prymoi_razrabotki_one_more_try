package com.bugtracker.api;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.MemberDto;
import com.bugtracker.api.dto.UpdateMemberRolesDto;
import com.bugtracker.service.ProjectMemberService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST API участников проекта (сценарий 4, IA «Участники»).
 * Права на управление участниками (TEAM_LEAD) появятся в промте 03.
 */
@RestController
@RequestMapping("/projects/{projectId}/members")
public class ProjectMemberController {

    private final ProjectMemberService memberService;

    public ProjectMemberController(ProjectMemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping
    public List<MemberDto> list(@PathVariable UUID projectId) {
        return memberService.list(projectId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MemberDto add(@PathVariable UUID projectId, @Valid @RequestBody AddMemberDto dto) {
        return memberService.add(projectId, dto);
    }

    @PutMapping("/{memberId}/roles")
    public MemberDto updateRoles(@PathVariable UUID projectId, @PathVariable UUID memberId,
                                 @Valid @RequestBody UpdateMemberRolesDto dto) {
        return memberService.updateRoles(projectId, memberId, dto);
    }

    @DeleteMapping("/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID projectId, @PathVariable UUID memberId) {
        memberService.delete(projectId, memberId);
    }
}
