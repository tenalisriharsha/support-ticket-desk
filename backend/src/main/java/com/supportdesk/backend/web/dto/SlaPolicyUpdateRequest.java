package com.supportdesk.backend.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SlaPolicyUpdateRequest(
        @Min(1) int firstResponseMinutes,
        @Min(1) int resolutionMinutes,
        @Min(1) @Max(100) int warningThresholdPercent,
        @NotNull Long version) {
}
