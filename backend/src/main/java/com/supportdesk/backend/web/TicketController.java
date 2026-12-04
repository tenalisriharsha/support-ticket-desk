package com.supportdesk.backend.web;

import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.security.AppUserPrincipal;
import com.supportdesk.backend.service.TicketService;
import com.supportdesk.backend.web.dto.TicketCreateRequest;
import com.supportdesk.backend.web.dto.TicketDetailDto;
import com.supportdesk.backend.web.dto.TicketSummaryDto;
import com.supportdesk.backend.web.dto.TicketUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping
    public Page<TicketSummaryDto> list(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) Long teamId,
            @RequestParam(required = false) String search,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Pageable pageable) {
        return ticketService.list(status, priority, categoryId, assigneeId, teamId, search,
                principal.getAppUser(), pageable);
    }

    @GetMapping("/{id}")
    public TicketDetailDto getById(@PathVariable Long id, @AuthenticationPrincipal AppUserPrincipal principal) {
        return ticketService.getById(id, principal.getAppUser());
    }

    @PostMapping
    public ResponseEntity<TicketDetailDto> create(
            @Valid @RequestBody TicketCreateRequest request,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        TicketDetailDto created = ticketService.create(request, principal.getAppUser());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('AGENT', 'MANAGER', 'ADMIN')")
    public TicketDetailDto update(
            @PathVariable Long id,
            @Valid @RequestBody TicketUpdateRequest request,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        return ticketService.update(id, request, principal.getAppUser());
    }
}
