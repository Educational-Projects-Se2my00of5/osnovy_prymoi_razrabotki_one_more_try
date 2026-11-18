import { Link, Outlet } from 'react-router-dom';
import { useAuth } from '../auth/auth-context';

/**
 * Общий каркас: шапка по макету Header (Ui-kit) — название, профиль и «Выход».
 * На гостевых страницах пользователь ещё null, поэтому профиль не показывается
 * (в макете входа/регистрации Header без профиля — свойство «Показывать профиль»).
 * После выхода редирект на /login делает гвард RequireAuth — он же вернёт
 * пользователя на исходную страницу после повторного входа.
 */
export function Layout() {
  const { user, logout } = useAuth();

  return (
    <div className="app">
      <header className="app-header">
        <Link to="/" className="app-title">
          Баг-трекер
        </Link>
        {user && (
          <div className="app-profile">
            <span className="app-nickname">{user.nickname}</span>
            <button type="button" className="btn btn-secondary" onClick={logout}>
              Выход
            </button>
          </div>
        )}
      </header>
      <main className="app-content">
        <Outlet />
      </main>
    </div>
  );
}
