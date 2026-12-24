import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useMatch, useParams } from 'react-router-dom';
import { ApiError } from '../api/ApiError';
import { listMembers } from '../api/members';
import { getProject } from '../api/projects';
import type { MemberDto, ProjectDto } from '../api/types';
import { useAuth } from '../auth/auth-context';
import { ProjectContext } from '../project/project-context';

/**
 * Каркас разделов проекта (макет «Обзор проекта»): ссылка назад, название,
 * вкладки с количеством тикетов и участников. Карточка тикета показывает
 * собственный заголовок и ссылку «Назад к проекту» (макет карточки), поэтому
 * для её маршрута вкладки не выводятся.
 */
export function ProjectLayout() {
  const { projectId } = useParams<{ projectId: string }>();
  const { pathname } = useLocation();
  const { user } = useAuth();
  const isTicketCard = useMatch('/projects/:projectId/tickets/:ticketId');

  const [project, setProject] = useState<ProjectDto | null>(null);
  const [members, setMembers] = useState<MemberDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const loadRequestId = useRef(0);

  const load = useCallback(async () => {
    if (!projectId) {
      return;
    }
    const requestId = ++loadRequestId.current;
    setError(null);
    try {
      const [loadedProject, loadedMembers] = await Promise.all([getProject(projectId), listMembers(projectId)]);
      if (requestId !== loadRequestId.current) {
        return;
      }
      setProject(loadedProject);
      setMembers(loadedMembers);
    } catch (err) {
      if (requestId !== loadRequestId.current) {
        return;
      }
      setError(err instanceof ApiError ? err.message : 'Не удалось загрузить проект');
    } finally {
      if (requestId === loadRequestId.current) {
        setLoading(false);
      }
    }
  }, [projectId]);

  // Смена проекта в рамках одного маршрута: сбрасываем прошлые данные до загрузки новых
  useEffect(() => {
    setLoading(true);
    setProject(null);
    setMembers([]);
  }, [projectId]);

  // Каждая вкладка/карточка проекта должна видеть актуальные проект и роли с сервера
  useEffect(() => {
    void load();
  }, [load, pathname]);

  // Возврат в окно/вкладку тоже перечитывает данные: роли могли изменить в другой сессии
  useEffect(() => {
    let timer: number | undefined;
    const refresh = () => {
      if (document.visibilityState !== 'visible') {
        return;
      }
      window.clearTimeout(timer);
      timer = window.setTimeout(() => void load(), 100);
    };
    window.addEventListener('focus', refresh);
    document.addEventListener('visibilitychange', refresh);
    return () => {
      window.clearTimeout(timer);
      window.removeEventListener('focus', refresh);
      document.removeEventListener('visibilitychange', refresh);
    };
  }, [load]);

  if (loading) {
    return (
      <div className="project-page">
        <p className="muted">Загрузка…</p>
      </div>
    );
  }

  if (error || !project || !projectId) {
    return (
      <div className="project-page">
        <Link to="/" className="back-link">
          ← К списку проектов
        </Link>
        <div className="empty-state">{error ?? 'Проект не найден'}</div>
      </div>
    );
  }

  const currentMember = members.find((member) => member.user.id === user?.id) ?? null;
  const contextValue = { project, members, currentMember, reload: load };

  if (isTicketCard) {
    return (
      <ProjectContext.Provider value={contextValue}>
        <Outlet />
      </ProjectContext.Provider>
    );
  }

  return (
    <ProjectContext.Provider value={contextValue}>
      <div className="project-page">
        <Link to="/" className="back-link">
          ← К списку проектов
        </Link>
        <h1 className="page-title">{project.title}</h1>
        <nav className="project-tabs">
          <NavLink
            to="."
            end
            className={({ isActive }) => (isActive ? 'project-tab project-tab-active' : 'project-tab')}
          >
            Главная
          </NavLink>
          <NavLink
            to="tickets"
            className={({ isActive }) => (isActive ? 'project-tab project-tab-active' : 'project-tab')}
          >
            Тикеты ({project.ticketCount})
          </NavLink>
          <NavLink
            to="members"
            className={({ isActive }) => (isActive ? 'project-tab project-tab-active' : 'project-tab')}
          >
            Участники ({project.memberCount})
          </NavLink>
        </nav>
        <Outlet />
      </div>
    </ProjectContext.Provider>
  );
}
