package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.domain.TicketStatus;

public record StatusCountDto(TicketStatus status, long count) {
}
