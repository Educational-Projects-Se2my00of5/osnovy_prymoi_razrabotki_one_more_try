import type { ProblemDetail } from './types';

/**
 * Ошибка API: HTTP-статус, разобранный ProblemDetail и ошибки валидации по полям.
 * message — понятный текст для показа пользователю (detail, затем title).
 */
export class ApiError extends Error {
  readonly status: number;
  readonly title: string | null;
  readonly detail: string | null;
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, problem: ProblemDetail | null) {
    super(problem?.detail ?? problem?.title ?? `Ошибка запроса (${status})`);
    this.name = 'ApiError';
    this.status = status;
    this.title = problem?.title ?? null;
    this.detail = problem?.detail ?? null;
    this.fieldErrors = problem?.errors ?? {};
  }
}
