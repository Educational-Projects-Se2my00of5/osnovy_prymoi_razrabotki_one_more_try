-- Сквозная нумерация тикетов для отображения «#N» (промт 07, макеты карточки
-- и реестра тикетов). Номер выдаётся из последовательности и уникален в рамках
-- всей системы; существующим тикетам присваивается в порядке создания.

CREATE SEQUENCE ticket_number_seq;

ALTER TABLE ticket ADD COLUMN number bigint;

UPDATE ticket t
SET number = n.seq
FROM (SELECT id, nextval('ticket_number_seq') AS seq
      FROM ticket
      ORDER BY created_at, id) n
WHERE t.id = n.id;

ALTER TABLE ticket ALTER COLUMN number SET NOT NULL;
-- Значение по умолчанию — страховка для вставок в обход сервиса;
-- приложение всегда передаёт номер явно.
ALTER TABLE ticket ALTER COLUMN number SET DEFAULT nextval('ticket_number_seq');
ALTER TABLE ticket ADD CONSTRAINT uq_ticket_number UNIQUE (number);
