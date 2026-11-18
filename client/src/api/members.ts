import { request } from './client';
import type { MemberDto, ProjectRole, Uuid } from './types';

/** Участники проекта (GET /projects/{projectId}/members). */
export function listMembers(projectId: Uuid): Promise<MemberDto[]> {
  return request<MemberDto[]>(`/projects/${projectId}/members`);
}

/** Добавление участника по логину (сценарий 4). */
export function addMember(projectId: Uuid, dto: { nickname: string; roles: ProjectRole[] }): Promise<MemberDto> {
  return request<MemberDto>(`/projects/${projectId}/members`, { method: 'POST', body: dto });
}

/** Обновление набора ролей участника (минимум одна роль — сценарий 4). */
export function updateMemberRoles(projectId: Uuid, memberId: Uuid, roles: ProjectRole[]): Promise<MemberDto> {
  return request<MemberDto>(`/projects/${projectId}/members/${memberId}/roles`, {
    method: 'PUT',
    body: { roles },
  });
}

export function deleteMember(projectId: Uuid, memberId: Uuid): Promise<void> {
  return request<void>(`/projects/${projectId}/members/${memberId}`, { method: 'DELETE' });
}
