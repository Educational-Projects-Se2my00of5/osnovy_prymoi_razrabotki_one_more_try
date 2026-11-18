import { Link } from 'react-router-dom';

/** Маршрут вне IA — выдаём страницу «не найдено» со ссылкой на список проектов. */
export function NotFoundPage() {
  return (
    <div className="placeholder-card">
      <h2 className="placeholder-title">Страница не найдена</h2>
      <Link to="/" className="back-link">
        ← К списку проектов
      </Link>
    </div>
  );
}
