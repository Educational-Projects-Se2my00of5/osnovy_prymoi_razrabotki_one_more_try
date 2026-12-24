-- Нумерация тикетов отдельно в каждом проекте (баг «Нумерация тикетов
-- во всех проектов использует одну и ту же последовательность»):
-- номера уникальны в паре (project_id, number), существующие тикеты
-- перенумеровываются по дате создания внутри своего проекта с 1.

ALTER TABLE ticket DROP CONSTRAINT uq_ticket_number;
ALTER TABLE ticket ALTER COLUMN number DROP DEFAULT;
DROP SEQUENCE ticket_number_seq;

WITH numbered AS (
    SELECT id, row_number() OVER (PARTITION BY project_id ORDER BY created_at, id) AS new_number
    FROM ticket
)
UPDATE ticket t
SET number = n.new_number
FROM numbered n
WHERE t.id = n.id;

ALTER TABLE ticket ADD CONSTRAINT uq_ticket_project_number UNIQUE (project_id, number);
