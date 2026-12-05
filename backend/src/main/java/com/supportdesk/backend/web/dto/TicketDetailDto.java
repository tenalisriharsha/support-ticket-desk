package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import java.time.Instant;
import java.util.List;

public record TicketDetailDto(
        Long id,
        String title,
        String description,
        TicketStatus status,
        TicketPriority priority,
        CategoryDto category,
        UserSummaryDto requester,
        UserSummaryDto assignee,
        TeamDto team,
        Instant createdAt,
        Instant updatedAt,
        long version,
        List<CommentDto> comments,
        List<AttachmentDto> attachments,
        List<ActivityLogDto> activity,
        SlaSummaryDto sla) {
}
