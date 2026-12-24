import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { downloadAttachment, listAttachments } from '../api/tickets';
import type { AttachmentDto } from '../api/types';
import { errorMessage } from '../utils/errors';
import { formatFileSize, isImageAttachment } from '../utils/display';

/**
 * Страница вложения для открытия по ссылке в новой вкладке/окне: файл
 * запрашивается с Bearer-токеном (как и в карточке тикета), поэтому прямой
 * переход на защищённый /api/files/** не нужен.
 */
export function AttachmentPage() {
  const { ticketId = '', attachmentId = '' } = useParams<{ ticketId: string; attachmentId: string }>();
  const [attachment, setAttachment] = useState<AttachmentDto | null>(null);
  const [objectUrl, setObjectUrl] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [imageError, setImageError] = useState(false);

  useEffect(() => {
    let cancelled = false;
    let createdUrl: string | null = null;
    setLoading(true);
    setError(null);
    setImageError(false);

    void (async () => {
      try {
        const attachments = await listAttachments(ticketId);
        const found = attachments.find((item) => item.id === attachmentId);
        if (!found) {
          throw new Error('Вложение не найдено');
        }
        const blob = await downloadAttachment(found.fileUrl);
        if (cancelled) {
          return;
        }
        createdUrl = URL.createObjectURL(blob);
        setAttachment(found);
        setObjectUrl(createdUrl);
      } catch (err) {
        if (!cancelled) {
          setError(errorMessage(err, 'Не удалось открыть вложение'));
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    })();

    return () => {
      cancelled = true;
      if (createdUrl) {
        URL.revokeObjectURL(createdUrl);
      }
    };
  }, [ticketId, attachmentId]);

  if (loading) {
    return (
      <div className="attachment-viewer-page">
        <p className="attachment-viewer-loading">Загрузка вложения…</p>
      </div>
    );
  }

  if (error || !attachment || !objectUrl) {
    return (
      <div className="attachment-viewer-page">
        <div className="attachment-viewer-error">{error ?? 'Не удалось открыть вложение'}</div>
      </div>
    );
  }

  const isImage = isImageAttachment(attachment.fileName);

  return (
    <div className="attachment-viewer-page">
      <div className="attachment-viewer-bar">
        <span className="attachment-viewer-name">{attachment.fileName}</span>
        <span className="attachment-viewer-size">{formatFileSize(attachment.fileSize)}</span>
        <a className="attachment-viewer-download" href={objectUrl} download={attachment.fileName}>
          Скачать
        </a>
      </div>
      <div className="attachment-viewer-stage">
        {isImage ? (
          imageError ? (
            <div className="attachment-viewer-error-box">
              Не удалось показать изображение.
              <br />
              Скачайте файл по ссылке выше.
            </div>
          ) : (
            <img
              className="attachment-viewer-image"
              src={objectUrl}
              alt={attachment.fileName}
              onError={() => setImageError(true)}
            />
          )
        ) : (
          <div className="attachment-viewer-error-box">
            Предпросмотр файла недоступен.
            <br />
            Скачайте файл по ссылке выше.
          </div>
        )}
      </div>
    </div>
  );
}
