package com.supportdesk.backend.web.dto;

import jakarta.validation.constraints.NotNull;

public record EscalationRuleUpdateRequest(
        boolean enabled,
        boolean raisePriorityOnBreach,
        boolean reassignToTeamLeadOnBreach,
        boolean notifyTeamLeadOnBreach,
        @NotNull Long version) {
}
