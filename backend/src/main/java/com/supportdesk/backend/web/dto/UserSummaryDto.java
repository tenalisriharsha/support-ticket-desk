package com.supportdesk.backend.web.dto;

import com.supportdesk.backend.domain.Role;

public record UserSummaryDto(Long id, String email, String fullName, Role role) {
}
