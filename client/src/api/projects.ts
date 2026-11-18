import { request } from './client';
import type { ProjectDto, Uuid } from './types';

/** Список своих проектов (GET /projects). */
export function listProjects(): Promise<ProjectDto[]> {
  return request<ProjectDto[]>('/projects');
}

export function getProject(projectId: Uuid): Promise<ProjectDto> {
  return request<ProjectDto>(`/projects/${projectId}`);
}

/** Создание проекта (сценарий 1): создатель добавляется в проект как тимлид. */
export function createProject(dto: { title: string; description?: string }): Promise<ProjectDto> {
  return request<ProjectDto>('/projects', { method: 'POST', body: dto });
}

/** Редактирование проекта (матрица: тимлид). */
export function updateProject(projectId: Uuid, dto: { title: string; description?: string }): Promise<ProjectDto> {
  return request<ProjectDto>(`/projects/${projectId}`, { method: 'PUT', body: dto });
}

export function deleteProject(projectId: Uuid): Promise<void> {
  return request<void>(`/projects/${projectId}`, { method: 'DELETE' });
}
