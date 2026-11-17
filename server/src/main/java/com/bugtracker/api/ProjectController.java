package com.bugtracker.api;

import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.ProjectDto;
import com.bugtracker.api.dto.UpdateProjectDto;
import com.bugtracker.service.ProjectService;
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
 * REST API проектов (сценарий 1, IA «Список проектов» и «Главная»).
 * Создатель проекта определяется из JWT; управление проектом — тимлид.
 */
@RestController
@RequestMapping("/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    public List<ProjectDto> list() {
        return projectService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectDto create(@Valid @RequestBody CreateProjectDto dto) {
        return projectService.create(dto);
    }

    @GetMapping("/{projectId}")
    public ProjectDto get(@PathVariable UUID projectId) {
        return projectService.get(projectId);
    }

    @PutMapping("/{projectId}")
    public ProjectDto update(@PathVariable UUID projectId, @Valid @RequestBody UpdateProjectDto dto) {
        return projectService.update(projectId, dto);
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID projectId) {
        projectService.delete(projectId);
    }
}
