-- На проде комментарии разработчика писали в поле release, пока отдельного поля не было.
-- Если в релизе больше 15 символов — это комментарий: переносим его в developer_comment
-- (заменяя прежнее значение) и очищаем релиз.
UPDATE fix_record
SET developer_comment = release,
    release = NULL
WHERE release IS NOT NULL
  AND char_length(release) > 15;

-- Релиз — короткая метка версии, не длиннее 15 символов.
ALTER TABLE fix_record
    ADD CONSTRAINT ck_fix_record_release_length
        CHECK (release IS NULL OR char_length(release) <= 15);
