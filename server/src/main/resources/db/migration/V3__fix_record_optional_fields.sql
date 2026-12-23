-- Фиксация исправлений разработчиком: релиз, ссылки на коммиты/MR и комментарий
-- необязательны (решение №17) — не для каждого тикета нужны релиз или исправление.
ALTER TABLE fix_record ALTER COLUMN release DROP NOT NULL;

ALTER TABLE fix_record ADD COLUMN developer_comment text;
