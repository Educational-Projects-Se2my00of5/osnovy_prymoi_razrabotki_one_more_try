-- Уникальность названий проектов (баг «Одинаковые названия проектов»):
-- более поздние дубли переименовываются в «<название> копия (N)»,
-- затем создаётся уникальный индекс без учёта регистра.

DO $$
DECLARE
    duplicate RECORD;
    base_title text;
    suffix integer;
    candidate text;
BEGIN
    FOR duplicate IN
        SELECT id, title, created_at
        FROM (
            SELECT id, title, created_at,
                   row_number() OVER (PARTITION BY lower(title) ORDER BY created_at, id) AS rn
            FROM project
        ) ranked
        WHERE rn > 1
        ORDER BY created_at, id
    LOOP
        -- Оставляем запас под суффикс « копия (N)» в пределах varchar(255)
        base_title := left(duplicate.title, 235);
        suffix := 1;
        LOOP
            candidate := base_title || ' копия (' || suffix || ')';
            EXIT WHEN NOT EXISTS (
                SELECT 1 FROM project WHERE lower(title) = lower(candidate)
            );
            suffix := suffix + 1;
        END LOOP;
        UPDATE project SET title = candidate WHERE id = duplicate.id;
    END LOOP;
END $$;

CREATE UNIQUE INDEX uq_project_title_lower ON project (lower(title));
