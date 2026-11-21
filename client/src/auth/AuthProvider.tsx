import { useCallback, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import * as authApi from '../api/auth';
import { clearToken, getToken, setToken, UNAUTHORIZED_EVENT } from '../api/client';
import type { UserDto } from '../api/types';
import { AuthContext } from './auth-context';
import type { AuthContextValue } from './auth-context';

const USER_KEY = 'bugtracker.user';

function readStoredUser(): UserDto | null {
  try {
    const raw = localStorage.getItem(USER_KEY);
    if (!raw || !getToken()) {
      // Пользователь валиден только вместе с токеном
      return null;
    }
    const parsed: unknown = JSON.parse(raw);
    const candidate = parsed as Partial<UserDto> | null;
    if (
      candidate &&
      typeof candidate.id === 'string' &&
      typeof candidate.nickname === 'string' &&
      typeof candidate.email === 'string'
    ) {
      return candidate as UserDto;
    }
    return null;
  } catch {
    return null;
  }
}

function storeUser(user: UserDto | null): void {
  if (user) {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
  } else {
    localStorage.removeItem(USER_KEY);
  }
}

/** Провайдер сессии: хранит пользователя, обрабатывает 401 от API-клиента. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserDto | null>(readStoredUser);
  const navigate = useNavigate();
  const { pathname } = useLocation();

  useEffect(() => {
    // 401 от любого запроса: токен уже сброшен в клиенте — чистим сессию и на /login
    const onUnauthorized = () => {
      storeUser(null);
      setUser(null);
      if (pathname !== '/login' && pathname !== '/register') {
        navigate('/login', { replace: true });
      }
    };
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  }, [pathname, navigate]);

  const login = useCallback<AuthContextValue['login']>(async (email, password) => {
    const response = await authApi.login({ email, password });
    setToken(response.token);
    storeUser(response.user);
    setUser(response.user);
  }, []);

  const register = useCallback<AuthContextValue['register']>(
    async (email, nickname, password) => {
      await authApi.register({ email, nickname, password });
      // Регистрация самостоятельная (IA, замечания): после неё сразу входим
      await login(email, password);
    },
    [login],
  );

  const logout = useCallback(() => {
    // JWT stateless: выход — локальный сброс; на главную после входа вернёт гвард
    clearToken();
    storeUser(null);
    setUser(null);
    navigate('/login', { replace: true });
  }, [navigate]);

  const value = useMemo<AuthContextValue>(
    () => ({ user, login, register, logout }),
    [user, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
