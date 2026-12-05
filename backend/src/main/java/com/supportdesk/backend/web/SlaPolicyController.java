package com.supportdesk.backend.web;

import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.service.SlaPolicyService;
import com.supportdesk.backend.web.dto.SlaPolicyDto;
import com.supportdesk.backend.web.dto.SlaPolicyUpdateRequest;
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
@RequestMapping("/api/sla-policies")
@PreAuthorize("hasAnyRole('AGENT', 'MANAGER', 'ADMIN')")
public class SlaPolicyController {

    private final SlaPolicyService slaPolicyService;

    public SlaPolicyController(SlaPolicyService slaPolicyService) {
        this.slaPolicyService = slaPolicyService;
    }

    @GetMapping
    public List<SlaPolicyDto> list() {
        return slaPolicyService.list();
    }

    @PutMapping("/{priority}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public SlaPolicyDto update(@PathVariable TicketPriority priority, @Valid @RequestBody SlaPolicyUpdateRequest request) {
        return slaPolicyService.update(priority, request);
    }
}
