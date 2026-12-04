package com.supportdesk.backend.web.dto;

import java.time.Instant;

public record CommentDto(Long id, UserSummaryDto author, String body, boolean internal, Instant createdAt) {
}
