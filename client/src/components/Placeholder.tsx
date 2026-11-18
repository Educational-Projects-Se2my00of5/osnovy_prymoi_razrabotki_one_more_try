/** Заглушка страницы (промт 06 — только каркас; данные и формы — промт 07). */
export function Placeholder({ title }: { title: string }) {
  return (
    <div className="placeholder-card">
      <h2 className="placeholder-title">{title}</h2>
      <p className="placeholder-text">Страница в разработке</p>
    </div>
  );
}
