import type { ReactNode } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from './auth-context';

/**
 * Гвард авторизации (матрица: без сессии контент недоступен):
 * неавторизованных отправляет на /login без запоминания пути — после входа
 * пользователь всегда попадает на главную.
 */
export function RequireAuth({ children }: { children: ReactNode }) {
  const { user } = useAuth();
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  return children;
}

/**
 * Гвард гостевых страниц (/login, /register): авторизованных отправляет на
 * главную. После успешного входа/регистрации переход выполняет именно он.
 */
export function RequireGuest({ children }: { children: ReactNode }) {
  const { user } = useAuth();
  if (user) {
    return <Navigate to="/" replace />;
  }
  return children;
}
