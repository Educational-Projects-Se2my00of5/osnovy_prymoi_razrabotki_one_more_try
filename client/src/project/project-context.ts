import { createContext, useContext } from 'react';
import type { MemberDto, ProjectDto, ProjectRole } from '../api/types';

/** Данные проекта, общие для вкладок и карточки тикета. */
export interface ProjectContextValue {
  project: ProjectDto;
  members: MemberDto[];
  /** Участник проекта, соответствующий текущему пользователю. */
  currentMember: MemberDto | null;
  /** Перечитать проект и участников (после изменений). */
  reload(): Promise<void>;
}

export const ProjectContext = createContext<ProjectContextValue | null>(null);

/** Хук данных проекта. Бросает ошибку вне ProjectLayout — это ошибка сборки. */
export function useProject(): ProjectContextValue {
  const value = useContext(ProjectContext);
  if (!value) {
    throw new Error('useProject вызван вне ProjectLayout');
  }
  return value;
}

/** Есть ли у участника роль проекта. */
export function hasRole(member: MemberDto | null, role: ProjectRole): boolean {
  return member?.roles.includes(role) ?? false;
}
