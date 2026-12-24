import { useCallback, useEffect, useState } from 'react';
import type { ChangeEvent, FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError } from '../api/ApiError';
import {
  assignDeveloper,
  assignSelf,
  closeTicket,
  deleteTicket,
  downloadAttachment,
  getTicket,
  reopenTicket,
  setDeadline,
  setPriority,
  submitForReview,
  takeToWork,
  updateTicket,
  uploadAttachments,
} from '../api/tickets';
import type { AttachmentDto, MemberDto, TicketDto, TicketPriority } from '../api/types';
import { PriorityBadge, StatusBadge } from '../components/Badges';
import { Modal } from '../components/Modal';
import { hasRole, useProject } from '../project/project-context';
import {
  formatFileSize,
  formatLongDate,
  fromDateInputValue,
  PRIORITY_LABELS,
  PRIORITY_OPTIONS,
  toDateInputValue,
  VERDICT_LABELS,
} from '../utils/display';
import { attachmentLoadingHtml, attachmentViewerHtml } from '../utils/attachmentViewer';
import { errorMessage } from '../utils/errors';

type TicketModal = 'submit' | 'reopen' | 'close' | 'edit' | 'delete' | 'assign' | 'priority' | 'deadline' | null;

/** Предельный размер одного вложения — 5 МБ (совпадает с лимитом сервера). */
const MAX_ATTACHMENT_SIZE = 5 * 1024 * 1024;

/** Растровые изображения открываем в новой вкладке, остальные файлы скачиваем. */
function isImageAttachment(fileName: string): boolean {
  return /\.(png|jpe?g|gif|webp|bmp|avif)$/i.test(fileName);
}

/** Ссылка на коммит в записи исправления: полный адрес без обрезки. */
function FixRecordCommitLink({ link }: { link: string }) {
  return (
    <a className="chip chip-link record-chip" href={link} target="_blank" rel="noreferrer">
      {link}
    </a>
  );
}

/** Комментарий записи: короткий остаётся в строке с подписью, длинный переносится под неё. */
function FixRecordComment({ text }: { text: string | null }) {
  return (
    <div className="record-field record-field-inline record-field-wrap">
      <span className="record-field-label">Комментарий</span>
      {text ? <span className="record-comment">{text}</span> : <span className="record-muted">—</span>}
    </div>
  );
}

/**
 * Карточка тикета (макет «Карточка тикета»): описание, вложения, история
 * исправлений; справа — статус, ответственный, срок, автор и кнопки
 * жизненного цикла по матрице прав.
 */
export function TicketPage() {
  const { projectId = '', ticketId = '' } = useParams<{ projectId: string; ticketId: string }>();
  const navigate = useNavigate();
  const { project, members, currentMember, reload } = useProject();

  const [ticket, setTicket] = useState<TicketDto | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [attachmentError, setAttachmentError] = useState<string | null>(null);
  const [modal, setModal] = useState<TicketModal>(null);
  const [uploading, setUploading] = useState(false);
  const [downloadingId, setDownloadingId] = useState<string | null>(null);

  const loadTicket = useCallback(async () => {
    setError(null);
    try {
      setTicket(await getTicket(ticketId));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Не удалось загрузить тикет');
    } finally {
      setLoading(false);
    }
  }, [ticketId]);

  useEffect(() => {
    void loadTicket();
  }, [loadTicket]);

  /** Действия жизненного цикла возвращают DTO без вложений — перечитываем карточку. */
  const refresh = async () => {
    await loadTicket();
    await reload();
  };

  const handleTake = async () => {
    setActionError(null);
    try {
      await takeToWork(ticketId);
      await refresh();
    } catch (err) {
      setActionError(errorMessage(err, 'Не удалось взять тикет в работу'));
    }
  };

  const handleAssignSelf = async () => {
    setActionError(null);
    try {
      await assignSelf(ticketId);
      await refresh();
    } catch (err) {
      setActionError(errorMessage(err, 'Не удалось назначить тикет на себя'));
    }
  };

  const handleUpload = async (event: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(event.target.files ?? []);
    event.target.value = '';
    if (files.length === 0) {
      return;
    }
    setAttachmentError(null);
    const oversized = files.find((file) => file.size > MAX_ATTACHMENT_SIZE);
    if (oversized) {
      setAttachmentError(`Файл «${oversized.name}» больше 5 МБ`);
      return;
    }
    setUploading(true);
    try {
      await uploadAttachments(ticketId, files);
      await loadTicket();
    } catch (err) {
      setAttachmentError(errorMessage(err, 'Не удалось загрузить файлы'));
    } finally {
      setUploading(false);
    }
  };

  /** Вложения закрыты JWT: скачиваем через fetch. Изображения показываем на белом фоне. */
  const handleDownload = async (attachment: AttachmentDto) => {
    const isImage = isImageAttachment(attachment.fileName);
    // Вкладку открываем сразу по клику, иначе браузер заблокирует всплывающее окно.
    // Белая заглушка нужна, чтобы в тёмной теме не мелькала чёрная about:blank.
    const loadingUrl = isImage
      ? URL.createObjectURL(new Blob([attachmentLoadingHtml(attachment.fileName)], { type: 'text/html' }))
      : null;
    const imageTab = loadingUrl ? window.open(loadingUrl, '_blank') : null;
    if (loadingUrl && !imageTab) {
      URL.revokeObjectURL(loadingUrl);
    }
    setAttachmentError(null);
    setDownloadingId(attachment.id);
    try {
      const blob = await downloadAttachment(attachment.fileUrl);
      const objectUrl = URL.createObjectURL(blob);
      if (isImage) {
        // Своя HTML-страница вместо blob-изображения: белый фон и понятная ошибка.
        const viewerUrl = URL.createObjectURL(
          new Blob([attachmentViewerHtml(attachment.fileName, objectUrl)], { type: 'text/html' }),
        );
        if (imageTab) {
          imageTab.opener = null;
          imageTab.location.replace(viewerUrl);
        } else {
          window.open(viewerUrl, '_blank', 'noopener,noreferrer');
        }
        window.setTimeout(() => {
          URL.revokeObjectURL(viewerUrl);
          URL.revokeObjectURL(objectUrl);
          if (loadingUrl) {
            URL.revokeObjectURL(loadingUrl);
          }
        }, 300_000);
        return;
      }
      const link = document.createElement('a');
      link.href = objectUrl;
      link.download = attachment.fileName;
      link.click();
      // Даём браузеру время начать скачивание, затем освобождаем blob
      window.setTimeout(() => URL.revokeObjectURL(objectUrl), 60_000);
    } catch (err) {
      imageTab?.close();
      if (loadingUrl) {
        URL.revokeObjectURL(loadingUrl);
      }
      setAttachmentError(errorMessage(err, 'Не удалось скачать файл'));
    } finally {
      setDownloadingId(null);
    }
  };

  if (loading) {
    return (
      <div className="ticket-page">
        <p className="muted">Загрузка…</p>
      </div>
    );
  }

  if (error || !ticket) {
    return (
      <div className="ticket-page">
        <Link to={`/projects/${projectId}/tickets`} className="back-link">
          ← Назад к тикетам
        </Link>
        <div className="empty-state">{error ?? 'Тикет не найден'}</div>
      </div>
    );
  }

  const isTeamLead = hasRole(currentMember, 'TEAM_LEAD');
  const isTester = hasRole(currentMember, 'TESTER');
  const isDeveloper = hasRole(currentMember, 'DEVELOPER');
  const isAuthor = ticket.author.memberId === currentMember?.id;
  const isAssigned = ticket.assigned?.memberId === currentMember?.id;
  const isActive = ticket.status !== 'CLOSED';

  const canSubmit = isDeveloper && isAssigned && ticket.status === 'IN_PROGRESS';
  const canReopen = isTester && isAuthor && ticket.status === 'RESOLVED';
  const canTake =
    isDeveloper &&
    (ticket.status === 'CREATED' || ticket.status === 'REOPENED') &&
    (ticket.assigned === null || isAssigned);
  const canClose = isActive && ((isTester && isAuthor && ticket.status === 'RESOLVED') || isTeamLead);
  const canEdit = isTester && isAuthor && isActive;
  const canDelete = isTeamLead;
  const canAssign = isTeamLead && isActive;
  const canAssignSelf = isDeveloper && isActive && ticket.assigned === null;
  const canChangePriority = isTeamLead && isActive;
  const canChangeDeadline = (isTeamLead || (isTester && isAuthor)) && isActive;
  const canUpload = isTester && isAuthor && isActive;
  const developers = members.filter((member) => hasRole(member, 'DEVELOPER'));

  return (
    <div className="ticket-page">
      <Link to={`/projects/${project.id}/tickets`} className="back-link">
        ← Назад к тикетам
      </Link>
      <h1 className="page-title ticket-title">
        <span className="ticket-number">#{ticket.number}</span>
        {ticket.title}
      </h1>

      <div className="ticket-layout">
        <div className="card ticket-main">
          <section className="detail-section">
            <h2 className="detail-title">Описание</h2>
            <p className="detail-text">{ticket.description}</p>
          </section>

          <div className="card-divider" />

          <section className="detail-section">
            <h2 className="detail-title">Вложения</h2>
            {ticket.attachments.length === 0 ? (
              <p className="muted">Нет вложений.</p>
            ) : (
              <div className="chips">
                {ticket.attachments.map((attachment) => (
                  <a
                    key={attachment.id}
                    className="chip chip-file"
                    href={attachment.fileUrl}
                    target="_blank"
                    rel="noreferrer"
                    onClick={(event) => {
                      event.preventDefault();
                      void handleDownload(attachment);
                    }}
                  >
                    {attachment.fileName}{' '}
                    <span className="chip-size">
                      ({downloadingId === attachment.id ? 'скачиваем…' : formatFileSize(attachment.fileSize)})
                    </span>
                  </a>
                ))}
              </div>
            )}
            {canUpload && (
              <div className="attachment-upload">
                <label className={uploading ? 'btn btn-secondary btn-small btn-disabled' : 'btn btn-secondary btn-small'}>
                  {uploading ? 'Загружаем…' : 'Прикрепить файлы'}
                  <input type="file" multiple hidden onChange={handleUpload} disabled={uploading} />
                </label>
                <span className="attachment-hint">до 5 МБ на файл</span>
              </div>
            )}
            {attachmentError && <p className="form-error">{attachmentError}</p>}
          </section>

          <div className="card-divider" />

          <section className="detail-section">
            <h2 className="detail-title">Фиксация исправлений</h2>
            {ticket.fixRecords.length === 0 ? (
              <p className="muted">Записей пока нет.</p>
            ) : (
              <div className="record-list">
                {ticket.fixRecords.map((record, index) => (
                  <article key={record.id} className="record-card">
                    <div className="record-header">
                      <h3 className="record-title">Исправление № {index + 1}</h3>
                      <span className="badge record-status">{VERDICT_LABELS[record.verdict]}</span>
                    </div>

                    <section className="record-role-block" aria-label="Разработчик">
                      <div className="record-role-header">
                        <div className="record-role">
                          <span className="record-role-label">РАЗРАБОТЧИК</span>
                          <span className="record-role-name">{record.author.nickname}</span>
                        </div>
                        <div className="record-release">
                          <span className="record-release-label">Релиз:</span>
                          <span
                            className={
                              record.release ? 'record-release-value' : 'record-release-value record-muted'
                            }
                          >
                            {record.release ?? '—'}
                          </span>
                        </div>
                      </div>

                      <div className="record-fields">
                        {record.commitLinks.length === 0 && (
                          <div className="record-field record-field-inline">
                            <span className="record-field-label">Коммиты</span>
                            <span className="record-muted">—</span>
                          </div>
                        )}
                        {record.commitLinks.length === 1 && (
                          <div className="record-field record-field-inline">
                            <span className="record-field-label">Коммиты</span>
                            <div className="record-chips">
                              <FixRecordCommitLink link={record.commitLinks[0]} />
                            </div>
                          </div>
                        )}
                        {record.commitLinks.length > 1 && (
                          <div className="record-field">
                            <span className="record-field-label">Коммиты</span>
                            <div className="record-chips">
                              {record.commitLinks.map((link, linkIndex) => (
                                <FixRecordCommitLink key={`${record.id}-${linkIndex}`} link={link} />
                              ))}
                            </div>
                          </div>
                        )}
                        <FixRecordComment text={record.developerComment} />
                      </div>
                    </section>

                    <section className="record-role-block" aria-label="Тестировщик">
                      <div className="record-role">
                        <span className="record-role-label">ТЕСТИРОВЩИК</span>
                        <span className="record-role-name">{record.tester?.nickname ?? '—'}</span>
                      </div>
                      <div className="record-fields">
                        <FixRecordComment text={record.testerComment} />
                      </div>
                    </section>
                  </article>
                ))}
              </div>
            )}
          </section>
        </div>

        <aside className="card ticket-sidebar">
          <div className="sidebar-section">
            <span className="sidebar-label">Статус</span>
            <StatusBadge status={ticket.status} />
          </div>

          <div className="sidebar-section">
            <div className="sidebar-label-row">
              <span className="sidebar-label">Приоритет</span>
              {canChangePriority && (
                <button type="button" className="link-button" onClick={() => setModal('priority')}>
                  Изменить
                </button>
              )}
            </div>
            <PriorityBadge priority={ticket.priority} />
          </div>

          <div className="sidebar-section">
            <div className="sidebar-label-row">
              <span className="sidebar-label">Ответственный</span>
              {canAssign && (
                <button type="button" className="link-button" onClick={() => setModal('assign')}>
                  Изменить
                </button>
              )}
            </div>
            <span className="sidebar-value">{ticket.assigned?.nickname ?? '—'}</span>
            {canAssignSelf && (
              <button type="button" className="link-button" onClick={handleAssignSelf}>
                назначить на себя
              </button>
            )}
          </div>

          <div className="sidebar-section">
            <div className="sidebar-label-row">
              <span className="sidebar-label">Срок</span>
              {canChangeDeadline && (
                <button type="button" className="link-button" onClick={() => setModal('deadline')}>
                  Календарь
                </button>
              )}
            </div>
            <span className="sidebar-value">
              {ticket.deadline ? formatLongDate(ticket.deadline) : 'Не задан'}
            </span>
          </div>

          <div className="sidebar-section">
            <span className="sidebar-label">Автор</span>
            <span className="sidebar-value">{ticket.author.nickname}</span>
          </div>

          <div className="sidebar-actions">
            {canSubmit && (
              <button type="button" className="btn btn-soft btn-block" onClick={() => setModal('submit')}>
                Передать на проверку
              </button>
            )}
            {canReopen && (
              <button type="button" className="btn btn-soft btn-block" onClick={() => setModal('reopen')}>
                Вернуть тикет
              </button>
            )}
            {canTake && (
              <button type="button" className="btn btn-soft btn-block" onClick={handleTake}>
                Взять тикет в работу
              </button>
            )}
            {canClose && (
              <button type="button" className="btn btn-soft btn-block" onClick={() => setModal('close')}>
                Закрыть
              </button>
            )}
            {canEdit && (
              <button type="button" className="btn btn-secondary btn-block" onClick={() => setModal('edit')}>
                Редактировать
              </button>
            )}
            {canDelete && (
              <button type="button" className="btn btn-danger btn-block" onClick={() => setModal('delete')}>
                Удалить
              </button>
            )}
          </div>
          {actionError && <p className="form-error">{actionError}</p>}
        </aside>
      </div>

      {modal === 'submit' && (
        <SubmitReviewModal
          ticket={ticket}
          onClose={() => setModal(null)}
          onSubmit={async (release, commitLinks, developerComment) => {
            await submitForReview(ticket.id, { release, commitLinks, developerComment });
            await refresh();
          }}
        />
      )}
      {modal === 'reopen' && (
        <CommentModal
          title={`Возврат на доработку тикета #${ticket.number}`}
          submitLabel="Вернуть тикет"
          onClose={() => setModal(null)}
          onSubmit={async (comment) => {
            await reopenTicket(ticket.id, comment);
            await refresh();
          }}
        />
      )}
      {modal === 'close' && (
        <CommentModal
          title={`Закрытие тикета #${ticket.number}`}
          submitLabel="Закрыть тикет"
          onClose={() => setModal(null)}
          onSubmit={async (comment) => {
            await closeTicket(ticket.id, comment);
            await refresh();
          }}
        />
      )}
      {modal === 'edit' && (
        <EditTicketModal
          ticket={ticket}
          onClose={() => setModal(null)}
          onSubmit={async (title, description, priority) => {
            await updateTicket(ticket.id, { title, description, priority });
            await refresh();
          }}
        />
      )}
      {modal === 'delete' && (
        <DeleteTicketModal
          ticket={ticket}
          onClose={() => setModal(null)}
          onSubmit={async () => {
            await deleteTicket(ticket.id);
            await reload();
            navigate(`/projects/${project.id}/tickets`);
          }}
        />
      )}
      {modal === 'assign' && (
        <AssignModal
          developers={developers}
          currentAssignedId={ticket.assigned?.memberId ?? null}
          onClose={() => setModal(null)}
          onSubmit={async (memberId) => {
            await assignDeveloper(ticket.id, memberId);
            await refresh();
          }}
        />
      )}
      {modal === 'priority' && (
        <PriorityModal
          priority={ticket.priority}
          onClose={() => setModal(null)}
          onSubmit={async (priority) => {
            await setPriority(ticket.id, priority);
            await refresh();
          }}
        />
      )}
      {modal === 'deadline' && (
        <DeadlineModal
          deadline={ticket.deadline}
          onClose={() => setModal(null)}
          onSubmit={async (deadline) => {
            await setDeadline(ticket.id, deadline);
            await refresh();
          }}
        />
      )}
    </div>
  );
}

/* --- Модалки карточки тикета --- */

interface ModalShellProps {
  onClose: () => void;
}

interface SubmitReviewModalProps extends ModalShellProps {
  ticket: TicketDto;
  onSubmit: (
    release: string | null,
    commitLinks: string[],
    developerComment: string | null,
  ) => Promise<void>;
}

/** Передача на проверку (сценарий 10): все поля необязательны (решение №17). */
function SubmitReviewModal({ ticket, onClose, onSubmit }: SubmitReviewModalProps) {
  const [release, setRelease] = useState('');
  const [links, setLinks] = useState<string[]>(['']);
  const [comment, setComment] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const updateLink = (index: number, value: string) => {
    setLinks(links.map((link, position) => (position === index ? value : link)));
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const filledLinks = links.map((link) => link.trim()).filter(Boolean);
    if (filledLinks.some((link) => !/^https?:\/\/\S+$/.test(link))) {
      setError('Ссылка должна начинаться с http:// или https://');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit(release.trim() || null, filledLinks, comment.trim() || null);
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось передать тикет на проверку'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title={`Передача на проверку тикета #${ticket.number}`}
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="submit-review-form" className="btn btn-primary" disabled={submitting}>
            Передать на проверку
          </button>
        </>
      }
    >
      <form id="submit-review-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Релиз</span>
          <input
            className="field-input"
            value={release}
            onChange={(event) => setRelease(event.target.value)}
            placeholder="например, v1.0.4"
            maxLength={15}
            autoFocus
          />
        </label>
        <div className="field">
          <span className="field-label">Коммиты</span>
          {links.map((link, index) => (
            <div key={index} className="link-row">
              <input
                className={
                  error === 'Ссылка должна начинаться с http:// или https://'
                    ? 'field-input field-input-invalid'
                    : 'field-input'
                }
                value={link}
                onChange={(event) => updateLink(index, event.target.value)}
                placeholder="https://gitlab.com/project/mr/48"
              />
              {links.length > 1 && (
                <button
                  type="button"
                  className="btn btn-secondary btn-small"
                  aria-label="Удалить ссылку"
                  onClick={() => setLinks(links.filter((_, position) => position !== index))}
                >
                  ×
                </button>
              )}
            </div>
          ))}
          <button type="button" className="btn btn-secondary btn-small link-add" onClick={() => setLinks([...links, ''])}>
            +
          </button>
        </div>
        <label className="field">
          <span className="field-label">Комментарий</span>
          <textarea
            className="field-input field-textarea"
            rows={3}
            value={comment}
            onChange={(event) => setComment(event.target.value)}
            placeholder="Что сделано и на что обратить внимание при проверке…"
          />
        </label>
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}

interface CommentModalProps extends ModalShellProps {
  title: string;
  submitLabel: string;
  onSubmit: (comment: string | undefined) => Promise<void>;
}

/** Возврат и закрытие: комментарий необязателен (решение №1). */
function CommentModal({ title, submitLabel, onClose, onSubmit }: CommentModalProps) {
  const [comment, setComment] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit(comment.trim() || undefined);
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось выполнить действие'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title={title}
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="comment-form" className="btn btn-primary" disabled={submitting}>
            {submitLabel}
          </button>
        </>
      }
    >
      <form id="comment-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Комментарий (необязательно)</span>
          <textarea
            className="field-input field-textarea"
            rows={4}
            value={comment}
            onChange={(event) => setComment(event.target.value)}
            placeholder="Опишите, какие ошибки остались или что воспроизвелось повторно…"
            autoFocus
          />
        </label>
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}

interface EditTicketModalProps extends ModalShellProps {
  ticket: TicketDto;
  onSubmit: (title: string, description: string, priority: TicketPriority) => Promise<void>;
}

/** Редактирование (сценарий 7): название, описание и приоритет. */
function EditTicketModal({ ticket, onClose, onSubmit }: EditTicketModalProps) {
  const [title, setTitle] = useState(ticket.title);
  const [description, setDescription] = useState(ticket.description);
  const [priority, setPriority] = useState<TicketPriority>(ticket.priority);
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
      await onSubmit(title.trim(), description.trim(), priority);
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось сохранить тикет'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title={`Редактирование тикета #${ticket.number}`}
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="edit-ticket-form" className="btn btn-primary" disabled={submitting}>
            Сохранить
          </button>
        </>
      }
    >
      <form id="edit-ticket-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Название *</span>
          <input
            className={error && !title.trim() ? 'field-input field-input-invalid' : 'field-input'}
            value={title}
            onChange={(event) => setTitle(event.target.value)}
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

interface DeleteTicketModalProps extends ModalShellProps {
  ticket: TicketDto;
  onSubmit: () => Promise<void>;
}

/** Подтверждение удаления тикета (право тимлида). */
function DeleteTicketModal({ ticket, onClose, onSubmit }: DeleteTicketModalProps) {
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleDelete = async () => {
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit();
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось удалить тикет'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Удалить тикет?"
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="button" className="btn btn-danger" onClick={handleDelete} disabled={submitting}>
            Удалить
          </button>
        </>
      }
    >
      <p className="modal-text">
        Вы уверены, что хотите удалить тикет #{ticket.number}? Задача будет безвозвратно стёрта из реестра.
      </p>
      {error && <p className="form-error">{error}</p>}
    </Modal>
  );
}

interface AssignModalProps extends ModalShellProps {
  developers: MemberDto[];
  currentAssignedId: string | null;
  onSubmit: (memberId: string | null) => Promise<void>;
}

/** Назначение ответственного (сценарий 5): список разработчиков или «Оставить пустым». */
function AssignModal({ developers, currentAssignedId, onClose, onSubmit }: AssignModalProps) {
  const [selected, setSelected] = useState(currentAssignedId ?? '');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit(selected || null);
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось назначить ответственного'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Назначить ответственного"
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="assign-form" className="btn btn-primary" disabled={submitting}>
            Сохранить
          </button>
        </>
      }
    >
      <form id="assign-form" className="modal-form" onSubmit={handleSubmit}>
        <div className="checkbox-list">
          <label className="checkbox-field">
            <input type="radio" name="assigned" checked={selected === ''} onChange={() => setSelected('')} />
            <span>Оставить пустым</span>
          </label>
          {developers.map((member) => (
            <label key={member.id} className="checkbox-field">
              <input
                type="radio"
                name="assigned"
                checked={selected === member.id}
                onChange={() => setSelected(member.id)}
              />
              <span>{member.user.nickname}</span>
            </label>
          ))}
        </div>
        {developers.length === 0 && <p className="muted">В проекте нет разработчиков.</p>}
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}

interface PriorityModalProps extends ModalShellProps {
  priority: TicketPriority;
  onSubmit: (priority: TicketPriority) => Promise<void>;
}

/** Смена приоритета тимлидом (матрица прав). */
function PriorityModal({ priority, onClose, onSubmit }: PriorityModalProps) {
  const [selected, setSelected] = useState<TicketPriority>(priority);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit(selected);
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось изменить приоритет'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Изменить приоритет"
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="priority-form" className="btn btn-primary" disabled={submitting}>
            Сохранить
          </button>
        </>
      }
    >
      <form id="priority-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Приоритет</span>
          <select
            className="field-input"
            value={selected}
            onChange={(event) => setSelected(event.target.value as TicketPriority)}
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

interface DeadlineModalProps extends ModalShellProps {
  deadline: string | null;
  onSubmit: (deadline: string | null) => Promise<void>;
}

/** Назначение или снятие срока тимлидом или автором-тестировщиком (матрица прав). */
function DeadlineModal({ deadline, onClose, onSubmit }: DeadlineModalProps) {
  const [value, setValue] = useState(toDateInputValue(deadline));
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit(fromDateInputValue(value));
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось назначить срок'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Назначить срок"
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="deadline-form" className="btn btn-primary" disabled={submitting}>
            Сохранить
          </button>
        </>
      }
    >
      <form id="deadline-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Срок</span>
          <input
            type="date"
            className="field-input"
            value={value}
            onChange={(event) => setValue(event.target.value)}
            autoFocus
          />
        </label>
        <p className="muted">Оставьте поле пустым, чтобы снять срок.</p>
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}
