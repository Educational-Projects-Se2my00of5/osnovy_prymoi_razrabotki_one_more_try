import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { createTicket, listTickets } from '../api/tickets';
import type { TicketDto, TicketPriority, TicketStatus } from '../api/types';
import { hasRole, useProject } from '../project/project-context';
import { Modal } from '../components/Modal';
import { MultiSelectFilter } from '../components/MultiSelectFilter';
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
  statuses: TicketStatus[];
  priorities: TicketPriority[];
  assignedIds: string[];
  sort: 'priority' | 'createdAt';
  order: 'desc' | 'asc';
}

const STATUS_FILTER_OPTIONS = STATUS_OPTIONS.map((status) => ({
  value: status,
  label: STATUS_LABELS[status],
}));

const PRIORITY_FILTER_OPTIONS = PRIORITY_OPTIONS.map((priority) => ({
  value: priority,
  label: PRIORITY_LABELS[priority],
}));

/** Пустые списки в мультифильтрах означают «Все» (решение №23). */
function createDefaultFilters(): FilterState {
  return {
    query: '',
    statuses: [],
    priorities: [],
    assignedIds: [],
    sort: 'createdAt',
    order: 'asc',
  };
}

/** Реестр тикетов проекта (макет «Тикеты»): фильтры, сортировка, создание. */
export function TicketsPage() {
  const navigate = useNavigate();
  const { project, members, currentMember, reload } = useProject();
  const [tickets, setTickets] = useState<TicketDto[]>([]);
  const [applied, setApplied] = useState<FilterState>(createDefaultFilters);
  const [draft, setDraft] = useState<FilterState>(createDefaultFilters);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const canCreate = hasRole(currentMember, 'TESTER');
  const developers = members.filter((member) => hasRole(member, 'DEVELOPER'));
  const assignedOptions = developers.map((member) => ({
    value: member.id,
    label: member.user.nickname,
  }));

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setTickets(
        await listTickets(project.id, {
          query: applied.query.trim() || undefined,
          status: applied.statuses.length > 0 ? applied.statuses : undefined,
          priority: applied.priorities.length > 0 ? applied.priorities : undefined,
          assignedId: applied.assignedIds.length > 0 ? applied.assignedIds : undefined,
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
    setDraft(createDefaultFilters());
    setApplied(createDefaultFilters());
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
          <MultiSelectFilter
            label="Статус"
            options={STATUS_FILTER_OPTIONS}
            selected={draft.statuses}
            onChange={(statuses) => setDraft((current) => ({ ...current, statuses }))}
          />
          <MultiSelectFilter
            label="Приоритет"
            options={PRIORITY_FILTER_OPTIONS}
            selected={draft.priorities}
            onChange={(priorities) => setDraft((current) => ({ ...current, priorities }))}
          />
          <MultiSelectFilter
            label="Ответственный"
            options={assignedOptions}
            selected={draft.assignedIds}
            onChange={(assignedIds) => setDraft((current) => ({ ...current, assignedIds }))}
          />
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
