package com.supportdesk.backend.repository;

import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

public final class TicketSpecifications {

    private TicketSpecifications() {
    }

    public static Specification<Ticket> withFilters(
            TicketStatus status,
            TicketPriority priority,
            Long categoryId,
            Long assigneeId,
            Long teamId,
            String search) {
        return (root, query, cb) -> {
            var predicates = cb.conjunction();

            if (status != null) {
                predicates = cb.and(predicates, cb.equal(root.get("status"), status));
            }
            if (priority != null) {
                predicates = cb.and(predicates, cb.equal(root.get("priority"), priority));
            }
            if (categoryId != null) {
                predicates = cb.and(predicates, cb.equal(root.get("category").get("id"), categoryId));
            }
            if (assigneeId != null) {
                predicates = cb.and(predicates, cb.equal(root.get("assignee").get("id"), assigneeId));
            }
            if (teamId != null) {
                predicates = cb.and(predicates, cb.equal(root.get("team").get("id"), teamId));
            }
            if (StringUtils.hasText(search)) {
                String pattern = "%" + search.toLowerCase() + "%";
                predicates = cb.and(predicates, cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)));
            }

            return predicates;
        };
    }
}
