package com.supportdesk.backend.web.dto;

import java.util.List;

public record DashboardDto(
        long openTicketCount,
        List<StatusCountDto> ticketsByStatus,
        List<PriorityCountDto> openTicketsByPriority,
        long slaTrackedCount,
        long slaBreachedCount,
        double slaComplianceRate,
        Double avgFirstResponseMinutes,
        Double avgResolutionMinutes) {
}
