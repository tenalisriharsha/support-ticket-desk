package com.supportdesk.backend.web.dto;

import java.time.Instant;

public record AttachmentDto(
        Long id,
        String filename,
        String contentType,
        long sizeBytes,
        UserSummaryDto uploadedBy,
        Instant createdAt) {
}
