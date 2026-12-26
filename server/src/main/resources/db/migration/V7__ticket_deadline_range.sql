-- Срок тикета ограничен снизу 2000 годом (решение №25).
-- Исторические значения раньше 2000 года (например, 0965 год) сбрасываем в NULL.
UPDATE ticket
SET deadline = NULL
WHERE deadline < TIMESTAMP '2000-01-01 00:00:00';

ALTER TABLE ticket
    ADD CONSTRAINT ck_ticket_deadline_min
    CHECK (deadline IS NULL OR deadline >= TIMESTAMP '2000-01-01 00:00:00');
