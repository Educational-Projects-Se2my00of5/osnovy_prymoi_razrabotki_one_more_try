import { ApiError } from '../api/ApiError';

/**
 * Текст ошибки для пользователя: ошибка поля DTO (сервер) важнее общего detail,
 * иначе — detail ProblemDetail, затем запасной текст.
 */
export function errorMessage(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    const fieldError = Object.values(error.fieldErrors)[0];
    return fieldError ?? error.message;
  }
  return fallback;
}
