import type { FixVerdict, ProjectRole, TicketPriority, TicketStatus } from '../api/types';

/** Подписи значений enum — дословно из макетов и сценариев. */

export const STATUS_LABELS: Record<TicketStatus, string> = {
  CREATED: 'Создан',
  IN_PROGRESS: 'В работе',
  RESOLVED: 'Исправлен',
  REOPENED: 'Возвращён',
  CLOSED: 'Закрыт',
};

export const STATUS_OPTIONS: TicketStatus[] = ['CREATED', 'IN_PROGRESS', 'RESOLVED', 'REOPENED', 'CLOSED'];

export const PRIORITY_LABELS: Record<TicketPriority, string> = {
  LOW: 'Низкий',
  MEDIUM: 'Средний',
  HIGH: 'Высокий',
};

export const PRIORITY_OPTIONS: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH'];

export const ROLE_LABELS: Record<ProjectRole, string> = {
  TEAM_LEAD: 'Тимлид',
  TESTER: 'Тестировщик',
  DEVELOPER: 'Разработчик',
};

export const ROLE_OPTIONS: ProjectRole[] = ['TEAM_LEAD', 'DEVELOPER', 'TESTER'];

export const VERDICT_LABELS: Record<FixVerdict, string> = {
  PENDING: 'На проверке',
  APPROVED: 'Принято',
  REJECTED: 'Отклонено',
};

/** Русская форма множественного числа: 1 тикет, 2 тикета, 5 тикетов. */
export function pluralRu(count: number, forms: readonly [string, string, string]): string {
  const absolute = Math.abs(count) % 100;
  const last = absolute % 10;
  if (absolute > 10 && absolute < 20) {
    return forms[2];
  }
  if (last > 1 && last < 5) {
    return forms[1];
  }
  if (last === 1) {
    return forms[0];
  }
  return forms[2];
}

export function ticketsLabel(count: number): string {
  return `${count} ${pluralRu(count, ['тикет', 'тикета', 'тикетов'])}`;
}

export function membersLabel(count: number): string {
  return `${count} ${pluralRu(count, ['участник', 'участника', 'участников'])}`;
}

const MONTHS_GENITIVE = [
  'января',
  'февраля',
  'марта',
  'апреля',
  'мая',
  'июня',
  'июля',
  'августа',
  'сентября',
  'октября',
  'ноября',
  'декабря',
];

/** Дата в списках: 15.10. */
export function formatShortDate(iso: string): string {
  const [, month, day] = iso.slice(0, 10).split('-');
  return `${Number(day)}.${month}`;
}

/** Дата в карточке тикета: 14 октября 2026. */
export function formatLongDate(iso: string): string {
  const [year, month, day] = iso.slice(0, 10).split('-');
  return `${Number(day)} ${MONTHS_GENITIVE[Number(month) - 1]} ${year}`;
}

/** Значение для <input type="date"> из ISO LocalDateTime. */
export function toDateInputValue(iso: string | null): string {
  return iso ? iso.slice(0, 10) : '';
}

/** ISO LocalDateTime для API из значения <input type="date">; пусто — снять срок. */
export function fromDateInputValue(value: string): string | null {
  return value ? `${value}T00:00:00` : null;
}

/** Растровые изображения открываем в просмотрщике, остальные файлы скачиваем. */
export function isImageAttachment(fileName: string): boolean {
  return /\.(png|jpe?g|gif|webp|bmp|avif)$/i.test(fileName);
}

/** Размер файла как в макете: 14 КБ, 1.2 МБ. */
export function formatFileSize(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} Б`;
  }
  const kilobytes = bytes / 1024;
  if (kilobytes < 1024) {
    return `${Math.round(kilobytes)} КБ`;
  }
  return `${(kilobytes / 1024).toFixed(1)} МБ`;
}
