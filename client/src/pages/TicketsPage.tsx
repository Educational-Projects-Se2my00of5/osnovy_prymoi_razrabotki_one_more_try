import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { createTicket, listTickets } from '../api/tickets';
import type { TicketDto, TicketPriority, TicketStatus } from '../api/types';
import { hasRole, useProject } from '../project/project-context';
import { Modal } from '../components/Modal';
import {
  formatShortDate,
  PRIORITY_LABELS,
  PRIORITY_OPTIONS,
  STATUS_LABELS,
  STATUS_OPTIONS,
} from '../utils/display';
import { errorMessage } from '../utils/errors';

interface FilterState {
  query: string;
  status: TicketStatus | '';
  priority: TicketPriority | '';
  assignedId: string;
  sort: 'priority' | 'createdAt';
  order: 'desc' | 'asc';
}

const DEFAULT_FILTERS: FilterState = {
  query: '',
  status: '',
  priority: '',
  assignedId: '',
  sort: 'createdAt',
  order: 'asc',
};

/** Реестр тикетов проекта (макет «Тикеты»): фильтры, сортировка, создание. */
export function TicketsPage() {
  const navigate = useNavigate();
  const { project, members, currentMember, reload } = useProject();
  const [tickets, setTickets] = useState<TicketDto[]>([]);
  const [applied, setApplied] = useState<FilterState>(DEFAULT_FILTERS);
  const [draft, setDraft] = useState<FilterState>(DEFAULT_FILTERS);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const canCreate = hasRole(currentMember, 'TESTER');
  const developers = members.filter((member) => hasRole(member, 'DEVELOPER'));

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setTickets(
        await listTickets(project.id, {
          query: applied.query.trim() || undefined,
          status: applied.status || undefined,
          priority: applied.priority || undefined,
          assignedId: applied.assignedId || undefined,
          sort: applied.sort,
          order: applied.order,
        }),
      );
    } catch (err) {
      setError(errorMessage(err, 'Не удалось загрузить тикеты'));
    } finally {
      setLoading(false);
    }
  }, [project.id, applied]);

  useEffect(() => {
    void load();
  }, [load]);

  const handleReset = () => {
    setDraft(DEFAULT_FILTERS);
    setApplied(DEFAULT_FILTERS);
  };

  const handleCreated = async (ticket: TicketDto) => {
    await reload();
    setCreateOpen(false);
    // Сценарий 6: после создания открывается карточка тикета
    navigate(`/projects/${project.id}/tickets/${ticket.id}`);
  };

  return (
    <>
      <div className="card">
        <div className="card-header">
          <h2 className="card-title">Реестр тикетов</h2>
          {canCreate && (
            <button type="button" className="btn btn-primary" onClick={() => setCreateOpen(true)}>
              + Создать тикет
            </button>
          )}
        </div>
        <div className="card-divider" />

        <div className="filters">
          <input
            className="field-input filter-search"
            value={draft.query}
            onChange={(event) => setDraft({ ...draft, query: event.target.value })}
            placeholder="Поиск по тикетам"
          />
          <select
            className="field-input filter-select"
            aria-label="Статус"
            value={draft.status}
            onChange={(event) => setDraft({ ...draft, status: event.target.value as TicketStatus | '' })}
          >
            <option value="">Статус: Все</option>
            {STATUS_OPTIONS.map((status) => (
              <option key={status} value={status}>
                Статус: {STATUS_LABELS[status]}
              </option>
            ))}
          </select>
          <select
            className="field-input filter-select"
            aria-label="Приоритет"
            value={draft.priority}
            onChange={(event) => setDraft({ ...draft, priority: event.target.value as TicketPriority | '' })}
          >
            <option value="">Приоритет: Все</option>
            {PRIORITY_OPTIONS.map((priority) => (
              <option key={priority} value={priority}>
                Приоритет: {PRIORITY_LABELS[priority]}
              </option>
            ))}
          </select>
          <select
            className="field-input filter-select"
            aria-label="Ответственный"
            value={draft.assignedId}
            onChange={(event) => setDraft({ ...draft, assignedId: event.target.value })}
          >
            <option value="">Ответственный: Все</option>
            {developers.map((member) => (
              <option key={member.id} value={member.id}>
                Ответственный: {member.user.nickname}
              </option>
            ))}
          </select>
          <select
            className="field-input filter-select"
            aria-label="Направление"
            value={draft.order}
            onChange={(event) => setDraft({ ...draft, order: event.target.value as 'desc' | 'asc' })}
          >
            <option value="desc">Направление: От большего</option>
            <option value="asc">Направление: От меньшего</option>
          </select>
          <div className="filters-sort">
            <select
              className="field-input filter-select"
              aria-label="Сортировка"
              value={draft.sort}
              onChange={(event) => setDraft({ ...draft, sort: event.target.value as 'priority' | 'createdAt' })}
            >
              <option value="priority">Сортировка: Приоритет</option>
              <option value="createdAt">Сортировка: Дата создания</option>
            </select>
            <div className="filters-actions">
              <button type="button" className="btn btn-secondary" onClick={handleReset}>
                Сбросить
              </button>
              <button type="button" className="btn btn-primary" onClick={() => setApplied(draft)}>
                Применить
              </button>
            </div>
          </div>
        </div>

        <div className="card-divider" />

        {error && <p className="form-error">{error}</p>}
        {loading ? (
          <p className="muted">Загрузка…</p>
        ) : tickets.length === 0 ? (
          <div className="empty-state">Тикеты не найдены.</div>
        ) : (
          <div className="ticket-list">
            {tickets.map((ticket) => (
              <Link key={ticket.id} to={`/projects/${project.id}/tickets/${ticket.id}`} className="ticket-row">
                <div className="ticket-row-head">
                  <span className="ticket-number">#{ticket.number}</span>
                  <span className="ticket-row-title">{ticket.title}</span>
                </div>
                <div className="ticket-meta">
                  <span>
                    <span className="ticket-meta-label">Статус -</span> {STATUS_LABELS[ticket.status]}
                  </span>
                  <span>
                    <span className="ticket-meta-label">Приоритет -</span> {PRIORITY_LABELS[ticket.priority]}
                  </span>
                  <span>
                    <span className="ticket-meta-label">Ответственный -</span>{' '}
                    {ticket.assigned?.nickname ?? '—'}
                  </span>
                  <span>
                    <span className="ticket-meta-label">Срок -</span>{' '}
                    {ticket.deadline ? formatShortDate(ticket.deadline) : 'Не задан'}
                  </span>
                </div>
              </Link>
            ))}
          </div>
        )}
      </div>

      {createOpen && (
        <CreateTicketModal
          projectId={project.id}
          onClose={() => setCreateOpen(false)}
          onCreated={handleCreated}
        />
      )}
    </>
  );
}

interface CreateTicketModalProps {
  projectId: string;
  onClose: () => void;
  onCreated: (ticket: TicketDto) => Promise<void>;
}

/** Модалка «Новый тикет» (сценарий 6): название и описание обязательны. */
function CreateTicketModal({ projectId, onClose, onCreated }: CreateTicketModalProps) {
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [priority, setPriority] = useState<TicketPriority>('MEDIUM');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!title.trim() || !description.trim()) {
      setError('Заполните обязательные поля');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const ticket = await createTicket(projectId, {
        title: title.trim(),
        description: description.trim(),
        priority,
      });
      await onCreated(ticket);
    } catch (err) {
      setError(errorMessage(err, 'Не удалось создать тикет'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Новый тикет"
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="create-ticket-form" className="btn btn-primary" disabled={submitting}>
            Создать тикет
          </button>
        </>
      }
    >
      <form id="create-ticket-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Название *</span>
          <input
            className={error && !title.trim() ? 'field-input field-input-invalid' : 'field-input'}
            value={title}
            onChange={(event) => setTitle(event.target.value)}
            placeholder="Краткая суть бага"
            autoFocus
          />
        </label>
        <label className="field">
          <span className="field-label">Описание *</span>
          <textarea
            className={
              error && !description.trim()
                ? 'field-input field-textarea field-input-invalid'
                : 'field-input field-textarea'
            }
            rows={5}
            value={description}
            onChange={(event) => setDescription(event.target.value)}
            placeholder="Приложение для переводов, платежей и управления счетами. Стек: Flutter, Kotlin, PostgreSQL."
          />
        </label>
        <label className="field">
          <span className="field-label">Приоритет</span>
          <select
            className="field-input"
            value={priority}
            onChange={(event) => setPriority(event.target.value as TicketPriority)}
          >
            {PRIORITY_OPTIONS.map((option) => (
              <option key={option} value={option}>
                {PRIORITY_LABELS[option]}
              </option>
            ))}
          </select>
        </label>
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}
