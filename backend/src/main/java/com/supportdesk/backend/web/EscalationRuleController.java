package com.supportdesk.backend.web;

import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.service.EscalationRuleService;
import com.supportdesk.backend.web.dto.EscalationRuleDto;
import com.supportdesk.backend.web.dto.EscalationRuleUpdateRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/escalation-rules")
@PreAuthorize("hasAnyRole('AGENT', 'MANAGER', 'ADMIN')")
public class EscalationRuleController {

    private final EscalationRuleService escalationRuleService;

    public EscalationRuleController(EscalationRuleService escalationRuleService) {
        this.escalationRuleService = escalationRuleService;
    }

    @GetMapping
    public List<EscalationRuleDto> list() {
        return escalationRuleService.list();
    }

    @PutMapping("/{priority}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public EscalationRuleDto update(
            @PathVariable TicketPriority priority, @Valid @RequestBody EscalationRuleUpdateRequest request) {
        return escalationRuleService.update(priority, request);
    }
}
