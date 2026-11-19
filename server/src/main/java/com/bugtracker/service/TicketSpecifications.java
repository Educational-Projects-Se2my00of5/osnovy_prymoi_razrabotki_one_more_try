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
 * Фильтры списка тикетов (сценарий 3): поиск по названию, статус, приоритет,
 * ответственный. Сортировка выполняется в сервисе (приоритет требует
 * неалфавитного порядка). Фильтр статуса добавлен под макет «Статус: Все».
 */
public final class TicketSpecifications {

    private TicketSpecifications() {
    }

    public static Specification<Ticket> forProject(UUID projectId, String query, TicketStatus status,
                                                   TicketPriority priority, UUID assignedMemberId) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("project").get("id"), projectId));
            if (query != null && !query.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("title")), "%" + query.toLowerCase() + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (assignedMemberId != null) {
                predicates.add(cb.equal(root.get("assigned").get("id"), assignedMemberId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
