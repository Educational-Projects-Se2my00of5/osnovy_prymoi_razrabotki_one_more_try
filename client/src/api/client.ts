import { ApiError } from './ApiError';
import type { ProblemDetail } from './types';

const API_BASE = '/api';
const TOKEN_KEY = 'bugtracker.token';

/** Событие «сессия недействительна» — слушает AuthProvider (401 от любого запроса). */
export const UNAUTHORIZED_EVENT = 'bugtracker:unauthorized';

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY);
}

type QueryParam = string | number | null | undefined | (string | number)[];

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  /** Тело запроса: JSON-значение или FormData (multipart для вложений). */
  body?: unknown;
  /** Параметры строки запроса; null и undefined пропускаются, массивы идут повторами. */
  query?: Record<string, QueryParam>;
  /** Не прикреплять Bearer-токен — для эндпоинтов аутентификации (/auth/*). */
  skipAuth?: boolean;
}

function buildUrl(path: string, query: RequestOptions['query']): string {
  const url = new URL(API_BASE + path, window.location.origin);
  if (query) {
    for (const [key, value] of Object.entries(query)) {
      if (Array.isArray(value)) {
        // Мультивыбор фильтров: status=CREATED&status=IN_PROGRESS (решение №23)
        for (const item of value) {
          url.searchParams.append(key, String(item));
        }
      } else if (value !== null && value !== undefined) {
        url.searchParams.set(key, String(value));
      }
    }
  }
  return `${url.pathname}${url.search}`;
}

async function parseProblem(response: Response): Promise<ProblemDetail | null> {
  try {
    const text = await response.text();
    if (!text) {
      return null;
    }
    const parsed: unknown = JSON.parse(text);
    return parsed && typeof parsed === 'object' ? (parsed as ProblemDetail) : null;
  } catch {
    return null;
  }
}

/**
 * Базовый HTTP-запрос к API: JSON, Bearer-токен из localStorage,
 * разбор ProblemDetail при ошибках, 401 → сброс сессии и редирект на /login.
 */
export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const headers = new Headers();
  const token = options.skipAuth ? null : getToken();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  let body: BodyInit | undefined;
  if (options.body instanceof FormData) {
    // Content-Type не ставим: браузер сам добавит multipart boundary
    body = options.body;
  } else if (options.body !== undefined) {
    headers.set('Content-Type', 'application/json');
    body = JSON.stringify(options.body);
  }

  const response = await fetch(buildUrl(path, options.query), {
    method: options.method ?? 'GET',
    headers,
    body,
  });

  if (response.status === 401) {
    // Токена нет или он просрочен: чистим хранилище и сообщаем провайдеру сессии
    clearToken();
    window.dispatchEvent(new CustomEvent(UNAUTHORIZED_EVENT));
  }
  if (!response.ok) {
    throw new ApiError(response.status, await parseProblem(response));
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

/**
 * Запрос бинарного файла (вложения) с Bearer-токеном. Обычная ссылка
 * <a href> не передаёт Authorization, а /api/files/** закрыт JWT.
 */
export async function requestBlob(path: string): Promise<Blob> {
  const headers = new Headers();
  const token = getToken();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const response = await fetch(buildUrl(path, undefined), { headers });

  if (response.status === 401) {
    clearToken();
    window.dispatchEvent(new CustomEvent(UNAUTHORIZED_EVENT));
  }
  if (!response.ok) {
    throw new ApiError(response.status, await parseProblem(response));
  }
  return response.blob();
}
