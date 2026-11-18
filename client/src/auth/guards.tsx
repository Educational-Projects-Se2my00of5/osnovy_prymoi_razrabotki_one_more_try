import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from './auth-context';

/**
 * Гвард авторизации (матрица: без сессии контент недоступен):
 * неавторизованных отправляет на /login, запоминая исходный путь.
 */
export function RequireAuth({ children }: { children: ReactNode }) {
  const { user } = useAuth();
  const location = useLocation();
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  return children;
}

/**
 * Гвард гостевых страниц (/login, /register): авторизованных отправляет на
 * запомненный при редиректе путь (или на список проектов). После успешного
 * входа/регистрации именно он выполняет переход — без гонки с формой.
 */
export function RequireGuest({ children }: { children: ReactNode }) {
  const { user } = useAuth();
  const location = useLocation();
  if (user) {
    const from = (location.state as { from?: string } | null)?.from ?? '/';
    return <Navigate to={from} replace />;
  }
  return children;
}
