import { useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { deleteProject, updateProject } from '../api/projects';
import { Modal } from '../components/Modal';
import { hasRole, useProject } from '../project/project-context';
import { errorMessage } from '../utils/errors';

/** Главная проекта (макет «Обзор проекта»): описание и управление для тимлида. */
export function ProjectHomePage() {
  const navigate = useNavigate();
  const { project, currentMember, reload } = useProject();
  const isTeamLead = hasRole(currentMember, 'TEAM_LEAD');
  const [editOpen, setEditOpen] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);

  return (
    <>
      <div className="card">
        <div className="card-header">
          <h2 className="card-title">О проекте</h2>
          {isTeamLead && (
            <div className="card-actions">
              <button type="button" className="btn btn-secondary" onClick={() => setEditOpen(true)}>
                Редактировать
              </button>
              <button type="button" className="btn btn-danger-outline" onClick={() => setDeleteOpen(true)}>
                Удалить проект
              </button>
            </div>
          )}
        </div>
        <div className="card-divider" />
        <div className="card-body">
          {project.description ? (
            <p className="project-description">{project.description}</p>
          ) : (
            <p className="muted">Описание не задано.</p>
          )}
        </div>
      </div>

      {editOpen && (
        <EditProjectModal projectId={project.id} title={project.title} description={project.description} onClose={() => setEditOpen(false)} onSaved={reload} />
      )}

      {deleteOpen && (
        <DeleteProjectModal
          projectId={project.id}
          onClose={() => setDeleteOpen(false)}
          onDeleted={() => navigate('/')}
        />
      )}
    </>
  );
}

interface EditProjectModalProps {
  projectId: string;
  title: string;
  description: string | null;
  onClose: () => void;
  onSaved: () => Promise<void>;
}

/** Модалка «Редактирование проекта»: те же поля, что при создании (сценарий 1). */
function EditProjectModal({ projectId, title, description, onClose, onSaved }: EditProjectModalProps) {
  const [nextTitle, setNextTitle] = useState(title);
  const [nextDescription, setNextDescription] = useState(description ?? '');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!nextTitle.trim()) {
      setError('Заполните обязательные поля');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await updateProject(projectId, {
        title: nextTitle.trim(),
        description: nextDescription.trim() || undefined,
      });
      await onSaved();
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось сохранить проект'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Редактирование проекта"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="edit-project-form" className="btn btn-primary" disabled={submitting}>
            Сохранить
          </button>
        </>
      }
    >
      <form id="edit-project-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Название проекта *</span>
          <input
            className={error && !nextTitle.trim() ? 'field-input field-input-invalid' : 'field-input'}
            value={nextTitle}
            onChange={(event) => setNextTitle(event.target.value)}
            autoFocus
          />
        </label>
        <label className="field">
          <span className="field-label">Описание проекта</span>
          <textarea
            className="field-input field-textarea"
            rows={3}
            value={nextDescription}
            onChange={(event) => setNextDescription(event.target.value)}
          />
        </label>
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}

interface DeleteProjectModalProps {
  projectId: string;
  onClose: () => void;
  onDeleted: () => void;
}

/** Подтверждение удаления проекта: действие необратимо. */
function DeleteProjectModal({ projectId, onClose, onDeleted }: DeleteProjectModalProps) {
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleDelete = async () => {
    setSubmitting(true);
    setError(null);
    try {
      await deleteProject(projectId);
      onDeleted();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось удалить проект'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Удалить проект?"
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="button" className="btn btn-danger" onClick={handleDelete} disabled={submitting}>
            Удалить проект
          </button>
        </>
      }
    >
      <p className="modal-text">
        Это действие необратимо. Все связанные тикеты, вложения и данные команды будут удалены.
      </p>
      {error && <p className="form-error">{error}</p>}
    </Modal>
  );
}
