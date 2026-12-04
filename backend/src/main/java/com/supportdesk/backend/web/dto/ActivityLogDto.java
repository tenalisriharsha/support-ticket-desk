package com.supportdesk.backend.web.dto;

import java.time.Instant;

public record ActivityLogDto(Long id, UserSummaryDto actor, String action, String details, Instant createdAt) {
}
