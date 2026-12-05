package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import java.time.Instant;

public record TicketSummaryDto(
        Long id,
        String title,
        TicketStatus status,
        TicketPriority priority,
        CategoryDto category,
        UserSummaryDto requester,
        UserSummaryDto assignee,
        TeamDto team,
        Instant createdAt,
        Instant updatedAt,
        SlaSummaryDto sla) {
}
