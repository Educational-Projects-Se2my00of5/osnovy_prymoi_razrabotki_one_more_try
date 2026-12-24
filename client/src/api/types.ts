/**
 * Типы контракта API — повторяют DTO бэкенда (com.bugtracker.api.dto).
 * UUID и даты приходят строками в JSON; enum-значения — строковые литералы.
 */

export type Uuid = string;

/** Роли участника проекта (domain.ProjectRole). */
export type ProjectRole = 'TEAM_LEAD' | 'TESTER' | 'DEVELOPER';

/** Статусы жизненного цикла тикета (domain.TicketStatus). */
export type TicketStatus = 'CREATED' | 'IN_PROGRESS' | 'RESOLVED' | 'REOPENED' | 'CLOSED';

/** Приоритеты тикета (domain.TicketPriority). */
export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH';

/** Вердикт тестировщика по записи исправления (domain.FixVerdict). */
export type FixVerdict = 'PENDING' | 'APPROVED' | 'REJECTED';

/** Публичные данные пользователя (UserDto). */
export interface UserDto {
  id: Uuid;
  nickname: string;
  email: string;
}

/** Ответ на вход (AuthResponseDto). */
export interface AuthResponseDto {
  token: string;
  user: UserDto;
}

/** Проект (ProjectDto), счётчики — для карточек и вкладок (промт 07). */
export interface ProjectDto {
  id: Uuid;
  title: string;
  description: string | null;
  createdAt: string;
  ticketCount: number;
  memberCount: number;
}

/** Участник проекта (MemberDto); inProgressCount — тикеты «В работе» на нём. */
export interface MemberDto {
  id: Uuid;
  user: UserDto;
  roles: ProjectRole[];
  inProgressCount: number;
}

/** Краткая ссылка на участника в тикете: автор или назначенный разработчик (TicketMemberDto). */
export interface TicketMemberDto {
  memberId: Uuid;
  nickname: string;
}

/** Вложение тикета (AttachmentDto). */
export interface AttachmentDto {
  id: Uuid;
  fileName: string;
  fileSize: number;
  fileUrl: string;
  uploadedBy: Uuid;
  createdAt: string;
}

/** Запись исправления: релиз, ссылки на коммиты/MR, комментарий разработчика, вердикт и комментарий тестировщика. */
export interface FixRecordDto {
  id: Uuid;
  release: string | null;
  commitLinks: string[];
  developerComment: string | null;
  verdict: FixVerdict;
  testerComment: string | null;
  createdAt: string;
  reviewedAt: string | null;
  author: TicketMemberDto;
  tester: TicketMemberDto | null;
}

/** Тикет (TicketDto): вместе с тикетом отдаются вложения и записи исправлений. */
export interface TicketDto {
  id: Uuid;
  projectId: Uuid;
  /** Номер тикета внутри проекта для отображения «#N». */
  number: number;
  title: string;
  description: string;
  deadline: string | null;
  status: TicketStatus;
  priority: TicketPriority;
  createdAt: string;
  closedAt: string | null;
  author: TicketMemberDto;
  assigned: TicketMemberDto | null;
  attachments: AttachmentDto[];
  fixRecords: FixRecordDto[];
}

/** ProblemDetail (RFC 9457) — формат ошибок бэкенда (GlobalExceptionHandler). */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  /** Ошибки валидации по полям DTO. */
  errors?: Record<string, string>;
}
