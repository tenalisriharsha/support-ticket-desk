package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.domain.TicketPriority;

public record SlaPolicyDto(
        Long id,
        TicketPriority priority,
        int firstResponseMinutes,
        int resolutionMinutes,
        int warningThresholdPercent,
        long version) {
}
