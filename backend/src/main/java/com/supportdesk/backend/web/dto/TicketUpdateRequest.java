package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TicketUpdateRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 4000) String description,
        @NotNull TicketStatus status,
        @NotNull TicketPriority priority,
        @NotNull Long categoryId,
        Long assigneeId,
        Long teamId,
        @NotNull Long version) {
}
