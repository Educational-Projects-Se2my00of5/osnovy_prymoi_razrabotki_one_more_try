import { request } from './client';
import type { AuthResponseDto, UserDto } from './types';

/**
 * Регистрация (POST /auth/register) → 201 и публичные данные пользователя.
 * skipAuth: сервер отклоняет и битый токен в Authorization (oauth2ResourceServer
 * проверяет предъявленные учётные данные до permitAll) — устаревший токен
 * из localStorage не должен ломать регистрацию.
 */
export function register(dto: { email: string; nickname: string; password: string }): Promise<UserDto> {
  return request<UserDto>('/auth/register', { method: 'POST', body: dto, skipAuth: true });
}

/** Вход (POST /auth/login) → JWT-токен и пользователь. */
export function login(dto: { email: string; password: string }): Promise<AuthResponseDto> {
  return request<AuthResponseDto>('/auth/login', { method: 'POST', body: dto, skipAuth: true });
}
