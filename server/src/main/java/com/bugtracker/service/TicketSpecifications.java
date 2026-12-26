package com.bugtracker.service;

import com.bugtracker.domain.Ticket;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;
import jakarta.persistence.criteria.Predicate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;

/**
 * Фильтры списка тикетов (сценарий 3): поиск по названию, статусы, приоритеты,
 * ответственные. В каждом множестве выбираются значения по «ИЛИ», между
 * фильтрами — «И» (решение №23). Сортировка выполняется в сервисе (приоритет
 * требует неалфавитного порядка).
 */
public final class TicketSpecifications {

    private TicketSpecifications() {
    }

    public static Specification<Ticket> forProject(UUID projectId, String query, List<TicketStatus> statuses,
                                                   List<TicketPriority> priorities, List<UUID> assignedMemberIds) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("project").get("id"), projectId));
            if (query != null && !query.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("title")), "%" + query.toLowerCase() + "%"));
            }
            if (statuses != null && !statuses.isEmpty()) {
                predicates.add(root.get("status").in(statuses));
            }
            if (priorities != null && !priorities.isEmpty()) {
                predicates.add(root.get("priority").in(priorities));
            }
            if (assignedMemberIds != null && !assignedMemberIds.isEmpty()) {
                predicates.add(root.get("assigned").get("id").in(assignedMemberIds));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
