package com.bugtracker.repository;

import com.bugtracker.domain.Ticket;
import com.bugtracker.domain.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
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

    /** Число тикетов автора в любом статусе, кроме указанного (для проверки снятия роли TESTER). */
    long countByAuthor_IdAndStatusNot(UUID authorMemberId, TicketStatus status);

    /** Вернуть в «Создан» тикеты «В работе», назначенные на участника (потеря роли DEVELOPER). */
    @Modifying(flushAutomatically = true)
    @Query("""
            update Ticket t
            set t.status = :created
            where t.assigned.id = :memberId and t.status = :inProgress
            """)
    int resetInProgressAssignedTo(@Param("memberId") UUID memberId,
                                  @Param("created") TicketStatus created,
                                  @Param("inProgress") TicketStatus inProgress);

    /** Снять участника с роли ответственного во всех его тикетах (потеря роли DEVELOPER). */
    @Modifying(flushAutomatically = true)
    @Query("update Ticket t set t.assigned = null where t.assigned.id = :memberId")
    int clearAssignedTo(@Param("memberId") UUID memberId);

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
