/**
 * HTML-страницы для просмотра вложений в новой вкладке. Браузерный просмотрщик
 * изображений рисует тёмный фон, а на прозрачных PNG чёрный текст теряется.
 * Своя страница с белым фоном показывает файл предсказуемо и даёт ссылку на скачивание.
 */

/** Экранирование текста для подстановки в HTML-шаблон. */
function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

/** Страница-заглушка на время скачивания: белая, без чёрной вкладки about:blank. */
export function attachmentLoadingHtml(fileName: string): string {
  const name = escapeHtml(fileName);
  return `<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${name}</title>
<style>
  html, body { margin: 0; height: 100%; background: #fff; color: #444; }
  body { display: flex; align-items: center; justify-content: center; font: 15px/1.4 system-ui, -apple-system, 'Segoe UI', sans-serif; }
  .loading { display: flex; flex-direction: column; align-items: center; gap: 14px; max-width: 80vw; }
  .spinner { width: 28px; height: 28px; border: 3px solid #e2e2e2; border-top-color: #555; border-radius: 50%; animation: spin .8s linear infinite; }
  .name { max-width: 70vw; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  @keyframes spin { to { transform: rotate(360deg); } }
</style>
</head>
<body><div class="loading"><div class="spinner"></div><div>Загрузка вложения…</div><div class="name">${name}</div></div></body>
</html>`;
}

/** Просмотр изображения на белом фоне + скачивание; при ошибке декодирования — сообщение. */
export function attachmentViewerHtml(fileName: string, imageUrl: string): string {
  const name = escapeHtml(fileName);
  const url = escapeHtml(imageUrl);
  return `<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>${name}</title>
<style>
  :root { color-scheme: light; }
  html, body { margin: 0; min-height: 100%; background: #fff; color: #1f1f1f; }
  body { font: 14px/1.4 system-ui, -apple-system, 'Segoe UI', sans-serif; }
  .viewer { min-height: 100vh; display: flex; flex-direction: column; }
  .bar { display: flex; align-items: center; gap: 16px; padding: 10px 16px; border-bottom: 1px solid #e6e6e6; background: #fff; }
  .name { flex: 1; min-width: 0; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .download { color: #1a56db; text-decoration: none; white-space: nowrap; }
  .download:hover { text-decoration: underline; }
  .stage { flex: 1; display: flex; align-items: center; justify-content: center; padding: 20px; background: #f5f5f5; }
  .image { display: block; max-width: 100%; max-height: calc(100vh - 112px); background: #fff; box-shadow: 0 6px 24px rgba(0, 0, 0, .18); }
  .error { display: none; max-width: 520px; padding: 24px; background: #fff; border: 1px solid #e6e6e6; border-radius: 10px; text-align: center; }
  .error.visible { display: block; }
</style>
</head>
<body>
<div class="viewer">
  <div class="bar">
    <span class="name">${name}</span>
    <a class="download" href="${url}" download="${name}">Скачать</a>
  </div>
  <div class="stage">
    <img class="image" alt="${name}">
    <div class="error" id="error">Не удалось показать изображение.<br>Скачайте файл по ссылке выше.</div>
  </div>
</div>
<script>
  const image = document.querySelector('.image');
  const error = document.getElementById('error');
  image.addEventListener('error', () => { image.hidden = true; error.classList.add('visible'); });
  image.src = ${JSON.stringify(imageUrl)};
</script>
</body>
</html>`;
}
