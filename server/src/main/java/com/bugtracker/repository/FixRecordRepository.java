package com.bugtracker.repository;

import com.bugtracker.domain.FixRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface FixRecordRepository extends JpaRepository<FixRecord, UUID> {

    /** Записи исправлений тикета в хронологическом порядке (блок «Фиксация исправлений»). */
    List<FixRecord> findByTicket_IdOrderByCreatedAtAsc(UUID ticketId);

    /** Записи исправлений нескольких тикетов одним запросом (для списка тикетов). */
    List<FixRecord> findByTicket_IdIn(Collection<UUID> ticketIds);
}
