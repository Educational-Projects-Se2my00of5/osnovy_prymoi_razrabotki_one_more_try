import { Link, NavLink, Outlet } from 'react-router-dom';

/** Разделы проекта по IA: Главная / Тикеты / Участники. */
const PROJECT_TABS = [
  { to: '.', label: 'Главная', end: true },
  { to: 'tickets', label: 'Тикеты', end: false },
  { to: 'members', label: 'Участники', end: false },
] as const;

/**
 * Каркас разделов проекта (макет «Обзор проекта»): ссылка назад, вкладки
 * разделов и содержимое вложенного маршрута.
 */
export function ProjectLayout() {
  return (
    <div className="project-page">
      <Link to="/" className="back-link">
        ← К списку проектов
      </Link>
      <nav className="project-tabs">
        {PROJECT_TABS.map((tab) => (
          <NavLink
            key={tab.to}
            to={tab.to}
            end={tab.end}
            className={({ isActive }) => (isActive ? 'project-tab project-tab-active' : 'project-tab')}
          >
            {tab.label}
          </NavLink>
        ))}
      </nav>
      <Outlet />
    </div>
  );
}
