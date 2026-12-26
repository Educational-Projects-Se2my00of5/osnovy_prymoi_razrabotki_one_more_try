-- Срок тикета ограничен диапазоном 2000–2100 год (решение №25).
-- Исторические значения вне диапазона (например, 0965 год) сбрасываем в NULL.
UPDATE ticket
SET deadline = NULL
WHERE deadline < TIMESTAMP '2000-01-01 00:00:00'
   OR deadline > TIMESTAMP '2100-12-31 23:59:59';

ALTER TABLE ticket
    ADD CONSTRAINT ck_ticket_deadline_range
    CHECK (deadline IS NULL
        OR (deadline >= TIMESTAMP '2000-01-01 00:00:00'
            AND deadline <= TIMESTAMP '2100-12-31 23:59:59'));
