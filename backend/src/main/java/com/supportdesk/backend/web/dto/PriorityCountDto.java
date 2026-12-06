package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.domain.TicketPriority;

public record PriorityCountDto(TicketPriority priority, long count) {
}
