import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { createProject, listProjects } from '../api/projects';
import type { ProjectDto } from '../api/types';
import { CountBadge } from '../components/Badges';
import { Modal } from '../components/Modal';
import { membersLabel, ticketsLabel } from '../utils/display';
import { errorMessage } from '../utils/errors';

/** Список проектов (макет «Проекты»): карточки со счётчиками и форма создания. */
export function ProjectsPage() {
  const navigate = useNavigate();
  const [projects, setProjects] = useState<ProjectDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);

  const load = useCallback(async () => {
    setError(null);
    try {
      setProjects(await listProjects());
    } catch (err) {
      setError(errorMessage(err, 'Не удалось загрузить проекты'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div className="page">
      <div className="page-header">
        <h1 className="page-title">Проекты</h1>
        <button type="button" className="btn btn-primary" onClick={() => setCreateOpen(true)}>
          Создать проект
        </button>
      </div>

      {error && <p className="form-error">{error}</p>}

      {loading ? (
        <p className="muted">Загрузка…</p>
      ) : projects.length === 0 ? (
        <div className="empty-state">Проекты не найдены.</div>
      ) : (
        <div className="project-grid">
          {projects.map((project) => (
            <Link key={project.id} to={`/projects/${project.id}`} className="project-card">
              <h2 className="project-card-title">{project.title}</h2>
              {project.description && <p className="project-card-description">{project.description}</p>}
              <div className="project-card-divider" />
              <div className="badge-row">
                <CountBadge>{ticketsLabel(project.ticketCount)}</CountBadge>
                <CountBadge>{membersLabel(project.memberCount)}</CountBadge>
              </div>
            </Link>
          ))}
        </div>
      )}

      {createOpen && (
        <CreateProjectModal
          onClose={() => setCreateOpen(false)}
          onCreated={(project) => navigate(`/projects/${project.id}`)}
        />
      )}
    </div>
  );
}

interface CreateProjectModalProps {
  onClose: () => void;
  onCreated: (project: ProjectDto) => void;
}

/** Модалка «Создание проекта» (сценарий 1): название обязательно, описание — нет. */
function CreateProjectModal({ onClose, onCreated }: CreateProjectModalProps) {
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!title.trim()) {
      setError('Заполните обязательные поля');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const project = await createProject({
        title: title.trim(),
        description: description.trim() || undefined,
      });
      onCreated(project);
    } catch (err) {
      setError(errorMessage(err, 'Не удалось создать проект'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Создание проекта"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="create-project-form" className="btn btn-primary" disabled={submitting}>
            Создать проект
          </button>
        </>
      }
    >
      <form id="create-project-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Название проекта *</span>
          <input
            className={error && !title.trim() ? 'field-input field-input-invalid' : 'field-input'}
            value={title}
            onChange={(event) => setTitle(event.target.value)}
            placeholder="Введите название"
            autoFocus
          />
        </label>
        <label className="field">
          <span className="field-label">Описание проекта</span>
          <input
            className="field-input"
            value={description}
            onChange={(event) => setDescription(event.target.value)}
            placeholder="Краткое описание целей и стека"
          />
        </label>
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}
