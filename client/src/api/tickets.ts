import { request, requestBlob } from './client';
import type { AttachmentDto, FixRecordDto, TicketDto, TicketPriority, TicketStatus, Uuid } from './types';

/**
 * Фильтры и сортировка списка тикетов (сценарий 3). Мультивыбор передаётся
 * повторяющимися параметрами; пустой список означает «все» (решение №23).
 */
export type TicketFilters = {
  query?: string;
  status?: TicketStatus[];
  priority?: TicketPriority[];
  assignedId?: Uuid[];
  sort?: 'createdAt' | 'priority';
  order?: 'asc' | 'desc';
};

/** Список тикетов проекта (GET /projects/{projectId}/tickets). */
export function listTickets(projectId: Uuid, filters: TicketFilters = {}): Promise<TicketDto[]> {
  return request<TicketDto[]>(`/projects/${projectId}/tickets`, { query: filters });
}

export function getTicket(ticketId: Uuid): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}`);
}

/** Создание тикета (сценарий 6): статус ставит сервер — CREATED. */
export function createTicket(
  projectId: Uuid,
  dto: { title: string; description: string; priority: TicketPriority },
): Promise<TicketDto> {
  return request<TicketDto>(`/projects/${projectId}/tickets`, { method: 'POST', body: dto });
}

/** Редактирование тикета (сценарий 7): title, description и priority; статус не меняется. */
export function updateTicket(
  ticketId: Uuid,
  dto: { title: string; description: string; priority: TicketPriority },
): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}`, { method: 'PUT', body: dto });
}

export function deleteTicket(ticketId: Uuid): Promise<void> {
  return request<void>(`/tickets/${ticketId}`, { method: 'DELETE' });
}

// --- Экшн-эндпоинты жизненного цикла (автомат состояний) ---

/** Взять в работу (сценарий 9): CREATED/REOPENED/RESOLVED → IN_PROGRESS. */
export function takeToWork(ticketId: Uuid): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}/take`, { method: 'POST' });
}

/** Передать на проверку (сценарий 10): все поля необязательны (решение №17). */
export function submitForReview(
  ticketId: Uuid,
  dto: { release: string | null; commitLinks: string[]; developerComment: string | null },
): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}/submit-review`, { method: 'POST', body: dto });
}

/** Вернуть на доработку (сценарий 8): комментарий необязателен (решение №1). */
export function reopenTicket(ticketId: Uuid, testerComment?: string): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}/reopen`, {
    method: 'POST',
    body: { testerComment: testerComment ?? null },
  });
}

/** Закрыть тикет: автор из «Исправлен» либо тимлид из любого активного статуса. */
export function closeTicket(ticketId: Uuid, testerComment?: string): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}/close`, {
    method: 'POST',
    body: { testerComment: testerComment ?? null },
  });
}

/** Назначить ответственного (сценарий 5): null — «Оставить пустым». */
export function assignDeveloper(ticketId: Uuid, assignedId: Uuid | null): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}/assign`, { method: 'POST', body: { assignedId } });
}

/**
 * «Назначить на себя» (макет карточки): только ответственный, статус
 * не меняется. Доступно разработчику, если ответственный не назначен.
 */
export function assignSelf(ticketId: Uuid): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}/assign-self`, { method: 'POST' });
}

/** Назначить дедлайн (матрица: тимлид); null — снять. Формат: ISO 8601. */
export function setDeadline(ticketId: Uuid, deadline: string | null): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}/deadline`, { method: 'POST', body: { deadline } });
}

/** Изменить приоритет (матрица: тимлид). */
export function setPriority(ticketId: Uuid, priority: TicketPriority): Promise<TicketDto> {
  return request<TicketDto>(`/tickets/${ticketId}/priority`, { method: 'POST', body: { priority } });
}

/** История записей исправлений (блок «Фиксация исправлений», СП-2). */
export function listFixRecords(ticketId: Uuid): Promise<FixRecordDto[]> {
  return request<FixRecordDto[]>(`/tickets/${ticketId}/fix-records`);
}

/** Скачивание вложения по fileUrl (/api/files/** требует JWT). */
export function downloadAttachment(fileUrl: string): Promise<Blob> {
  return requestBlob(fileUrl.startsWith('/api/') ? fileUrl.slice(4) : fileUrl);
}

/** Вложения тикета (extend «Прикрепить файлы», СП-1). */
export function listAttachments(ticketId: Uuid): Promise<AttachmentDto[]> {
  return request<AttachmentDto[]>(`/tickets/${ticketId}/attachments`);
}

/** Загрузка вложений: multipart-поле files (прикрепляет автор тикета). */
export function uploadAttachments(ticketId: Uuid, files: File[]): Promise<AttachmentDto[]> {
  const form = new FormData();
  files.forEach((file) => form.append('files', file));
  return request<AttachmentDto[]>(`/tickets/${ticketId}/attachments`, { method: 'POST', body: form });
}
