package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.sla.SlaStatus;
import java.time.Instant;

public record SlaSummaryDto(
        Instant firstResponseDueAt,
        Instant firstRespondedAt,
        SlaStatus firstResponseStatus,
        Instant resolutionDueAt,
        Instant resolvedAt,
        SlaStatus resolutionStatus,
        boolean paused,
        boolean escalated) {
}
