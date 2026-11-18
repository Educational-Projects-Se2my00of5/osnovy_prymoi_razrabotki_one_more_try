import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { ApiError } from '../api/ApiError';
import { useAuth } from '../auth/auth-context';

/**
 * Регистрация (IA, замечания: email, никнейм, пароль; на IA-диаграмме экрана нет).
 * После регистрации выполняется вход теми же учётными данными; переход после
 * входа выполняет гвард RequireGuest.
 */
export function RegisterPage() {
  const { register } = useAuth();
  const [email, setEmail] = useState('');
  const [nickname, setNickname] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await register(email, nickname, password);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Не удалось зарегистрироваться');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-box">
        <div className="auth-tabs">
          <Link to="/login" className="auth-tab auth-tab-inactive">
            Вход
          </Link>
          <span className="auth-tab auth-tab-active">Регистрация</span>
        </div>
        <form className="auth-form" onSubmit={handleSubmit}>
          <label className="field">
            <span className="field-label">Email *</span>
            <input
              className="field-input"
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              placeholder="Введите email"
              required
            />
          </label>
          <label className="field">
            <span className="field-label">Никнейм *</span>
            <input
              className="field-input"
              type="text"
              value={nickname}
              onChange={(event) => setNickname(event.target.value)}
              placeholder="Введите никнейм"
              required
            />
          </label>
          <label className="field">
            <span className="field-label">Пароль *</span>
            <input
              className="field-input"
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              placeholder="Введите пароль"
              required
            />
          </label>
          {error && <p className="form-error">{error}</p>}
          <button type="submit" className="btn btn-primary auth-submit" disabled={submitting}>
            {submitting ? 'Регистрируем…' : 'Зарегистрироваться'}
          </button>
        </form>
      </div>
    </div>
  );
}
