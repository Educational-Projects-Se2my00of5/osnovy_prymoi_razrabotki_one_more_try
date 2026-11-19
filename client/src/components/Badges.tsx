import type { ProjectRole, TicketPriority, TicketStatus } from '../api/types';
import { PRIORITY_LABELS, ROLE_LABELS, STATUS_LABELS } from '../utils/display';

/** Бейджи статусов, приоритетов и ролей по Ui-kit (светло-синие, синий текст). */

export function StatusBadge({ status }: { status: TicketStatus }) {
  return <span className="badge">{STATUS_LABELS[status]}</span>;
}

export function PriorityBadge({ priority }: { priority: TicketPriority }) {
  return <span className="badge">{PRIORITY_LABELS[priority]}</span>;
}

export function RoleBadge({ role }: { role: ProjectRole }) {
  return <span className="badge">{ROLE_LABELS[role]}</span>;
}

export function CountBadge({ children }: { children: string }) {
  return <span className="badge">{children}</span>;
}
