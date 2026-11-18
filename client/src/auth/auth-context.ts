import { createContext, useContext } from 'react';
import type { UserDto } from '../api/types';

/** Контракт сессии: текущий пользователь и операции входа/регистрации/выхода. */
export interface AuthContextValue {
  user: UserDto | null;
  login(email: string, password: string): Promise<void>;
  register(email: string, nickname: string, password: string): Promise<void>;
  logout(): void;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

/** Хук сессии. Бросает ошибку вне AuthProvider — это ошибка сборки приложения. */
export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (!value) {
    throw new Error('useAuth вызван вне AuthProvider');
  }
  return value;
}
