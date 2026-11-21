import { useState } from 'react';
import type { FormEvent } from 'react';
import { addMember, deleteMember, updateMemberRoles } from '../api/members';
import type { MemberDto, ProjectRole } from '../api/types';
import { RoleBadge } from '../components/Badges';
import { Modal } from '../components/Modal';
import { hasRole, useProject } from '../project/project-context';
import { ROLE_LABELS, ROLE_OPTIONS, ticketsLabel } from '../utils/display';
import { errorMessage } from '../utils/errors';

/** Участники проекта (макет «Участники»): список, роли, добавление и удаление. */
export function MembersPage() {
  const { project, members, currentMember, reload } = useProject();
  const isTeamLead = hasRole(currentMember, 'TEAM_LEAD');
  const teamLeadCount = members.filter((member) => hasRole(member, 'TEAM_LEAD')).length;
  const [addOpen, setAddOpen] = useState(false);
  const [rolesMember, setRolesMember] = useState<MemberDto | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<MemberDto | null>(null);

  return (
    <>
      <div className="card">
        <div className="card-header">
          <h2 className="card-title">Состав команды ({members.length})</h2>
          {isTeamLead && (
            <button type="button" className="btn btn-primary" onClick={() => setAddOpen(true)}>
              Добавить участника
            </button>
          )}
        </div>
        <div className="card-divider" />

        <table className="table">
          <thead>
            <tr>
              <th>Участник</th>
              <th>Роль в проекте</th>
              <th>В работе</th>
              {isTeamLead && <th>Действия</th>}
            </tr>
          </thead>
          <tbody>
            {members.map((member) => {
              const canDelete = !(hasRole(member, 'TEAM_LEAD') && teamLeadCount <= 1);
              return (
                <tr key={member.id}>
                  <td>
                    <div className="member-name">{member.user.nickname}</div>
                    <div className="member-email">{member.user.email}</div>
                  </td>
                  <td>
                    <div className="badge-row">
                      {ROLE_OPTIONS.filter((role) => member.roles.includes(role)).map((role) => (
                        <RoleBadge key={role} role={role} />
                      ))}
                    </div>
                  </td>
                  <td className="member-workload">
                    {member.inProgressCount > 0 ? ticketsLabel(member.inProgressCount) : '-'}
                  </td>
                  {isTeamLead && (
                    <td>
                      <div className="row-actions">
                        <button
                          type="button"
                          className="btn btn-secondary btn-small"
                          onClick={() => setRolesMember(member)}
                        >
                          Роли
                        </button>
                        {canDelete && (
                          <button
                            type="button"
                            className="btn btn-danger-outline btn-small"
                            onClick={() => setDeleteTarget(member)}
                          >
                            Удалить
                          </button>
                        )}
                      </div>
                    </td>
                  )}
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {addOpen && <AddMemberModal projectId={project.id} onClose={() => setAddOpen(false)} onAdded={reload} />}

      {rolesMember && (
        <RolesModal
          projectId={project.id}
          member={rolesMember}
          onClose={() => setRolesMember(null)}
          onSaved={reload}
        />
      )}

      {deleteTarget && (
        <DeleteMemberModal
          projectId={project.id}
          member={deleteTarget}
          onClose={() => setDeleteTarget(null)}
          onDeleted={reload}
        />
      )}
    </>
  );
}

/** Чекбоксы ролей проекта; порядок — как в макете (Тимлид, Разработчик, Тестировщик). */
function RoleCheckboxes({
  selected,
  onToggle,
}: {
  selected: ProjectRole[];
  onToggle: (role: ProjectRole) => void;
}) {
  return (
    <div className="checkbox-list">
      {ROLE_OPTIONS.map((role) => (
        <label key={role} className="checkbox-field">
          <input type="checkbox" checked={selected.includes(role)} onChange={() => onToggle(role)} />
          <span>{ROLE_LABELS[role]}</span>
        </label>
      ))}
    </div>
  );
}

interface AddMemberModalProps {
  projectId: string;
  onClose: () => void;
  onAdded: () => Promise<void>;
}

/** Модалка «Добавление участника» (сценарий 4): email и хотя бы одна роль. */
function AddMemberModal({ projectId, onClose, onAdded }: AddMemberModalProps) {
  const [email, setEmail] = useState('');
  const [roles, setRoles] = useState<ProjectRole[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const toggleRole = (role: ProjectRole) => {
    setRoles((current) => (current.includes(role) ? current.filter((item) => item !== role) : [...current, role]));
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!email.trim()) {
      setError('Укажите email');
      return;
    }
    if (roles.length === 0) {
      setError('Роли не выбраны');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await addMember(projectId, { email: email.trim(), roles });
      await onAdded();
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось добавить участника'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Добавление участника"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="add-member-form" className="btn btn-primary" disabled={submitting}>
            Добавить
          </button>
        </>
      }
    >
      <form id="add-member-form" className="modal-form" onSubmit={handleSubmit}>
        <label className="field">
          <span className="field-label">Email *</span>
          <input
            type="email"
            className={error && !email.trim() ? 'field-input field-input-invalid' : 'field-input'}
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            placeholder="Введите email"
            autoFocus
            required
          />
        </label>
        <div className="field">
          <span className="field-label">Роли в проекте</span>
          <RoleCheckboxes selected={roles} onToggle={toggleRole} />
        </div>
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}

interface RolesModalProps {
  projectId: string;
  member: MemberDto;
  onClose: () => void;
  onSaved: () => Promise<void>;
}

/** Модалка «Настройка ролей»: набор ролей участника, минимум одна. */
function RolesModal({ projectId, member, onClose, onSaved }: RolesModalProps) {
  const [roles, setRoles] = useState<ProjectRole[]>(member.roles);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const toggleRole = (role: ProjectRole) => {
    setRoles((current) => (current.includes(role) ? current.filter((item) => item !== role) : [...current, role]));
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (roles.length === 0) {
      setError('Роли не выбраны');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await updateMemberRoles(projectId, member.id, roles);
      await onSaved();
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось сохранить роли'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Настройка ролей"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="submit" form="roles-form" className="btn btn-primary" disabled={submitting}>
            Сохранить
          </button>
        </>
      }
    >
      <form id="roles-form" className="modal-form" onSubmit={handleSubmit}>
        <p className="modal-text">Email: {member.user.email}</p>
        <RoleCheckboxes selected={roles} onToggle={toggleRole} />
        {error && <p className="form-error">{error}</p>}
      </form>
    </Modal>
  );
}

interface DeleteMemberModalProps {
  projectId: string;
  member: MemberDto;
  onClose: () => void;
  onDeleted: () => Promise<void>;
}

/** Подтверждение удаления участника из проекта. */
function DeleteMemberModal({ projectId, member, onClose, onDeleted }: DeleteMemberModalProps) {
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleDelete = async () => {
    setSubmitting(true);
    setError(null);
    try {
      await deleteMember(projectId, member.id);
      await onDeleted();
      onClose();
    } catch (err) {
      setError(errorMessage(err, 'Не удалось удалить участника'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Исключить участника?"
      onClose={onClose}
      size="sm"
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Отмена
          </button>
          <button type="button" className="btn btn-danger" onClick={handleDelete} disabled={submitting}>
            Да
          </button>
        </>
      }
    >
      <p className="modal-text">
        Исключить пользователя из проекта? Назначенные на него тикеты станут неназначенными.
      </p>
      {error && <p className="form-error">{error}</p>}
    </Modal>
  );
}
