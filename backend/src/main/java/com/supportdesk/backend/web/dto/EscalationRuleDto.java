package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.domain.TicketPriority;

public record EscalationRuleDto(
        Long id,
        TicketPriority priority,
        boolean enabled,
        boolean raisePriorityOnBreach,
        boolean reassignToTeamLeadOnBreach,
        boolean notifyTeamLeadOnBreach,
        long version) {
}
