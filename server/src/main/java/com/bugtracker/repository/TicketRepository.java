package com.bugtracker.repository;

import com.bugtracker.domain.Ticket;
import com.bugtracker.domain.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID>, JpaSpecificationExecutor<Ticket> {

    /** Следующий номер тикета в рамках проекта (max + 1; проект блокируется в TicketService.create). */
    @Query("select coalesce(max(t.number), 0) + 1 from Ticket t where t.project.id = :projectId")
    long nextTicketNumber(@Param("projectId") UUID projectId);

    long countByProject_Id(UUID projectId);

    long countByAssigned_IdAndStatus(UUID assignedMemberId, TicketStatus status);

    /** Число тикетов по проектам — счётчики карточек списка проектов одним запросом. */
    @Query("select t.project.id as projectId, count(t) as total from Ticket t group by t.project.id")
    List<ProjectTicketCount> countTicketsByProject();

    /** Число тикетов в заданном статусе по ответственным — колонка «В работе» участников. */
    @Query("""
            select t.assigned.id as memberId, count(t) as total
            from Ticket t
            where t.project.id = :projectId and t.status = :status
            group by t.assigned.id
            """)
    List<MemberTicketCount> countByMemberAndStatus(@Param("projectId") UUID projectId,
                                                   @Param("status") TicketStatus status);

    interface ProjectTicketCount {
        UUID getProjectId();

        long getTotal();
    }

    interface MemberTicketCount {
        UUID getMemberId();

        long getTotal();
    }
}
