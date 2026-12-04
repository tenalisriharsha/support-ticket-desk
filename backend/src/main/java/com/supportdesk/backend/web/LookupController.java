package com.supportdesk.backend.web;

import com.supportdesk.backend.security.AppUserPrincipal;
import com.supportdesk.backend.service.LookupService;
import com.supportdesk.backend.web.TicketMapper;
import com.supportdesk.backend.web.dto.CategoryDto;
import com.supportdesk.backend.web.dto.TeamDto;
import com.supportdesk.backend.web.dto.UserSummaryDto;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LookupController {

    private final LookupService lookupService;
    private final TicketMapper mapper;

    public LookupController(LookupService lookupService, TicketMapper mapper) {
        this.lookupService = lookupService;
        this.mapper = mapper;
    }

    @GetMapping("/api/me")
    public UserSummaryDto me(@AuthenticationPrincipal AppUserPrincipal principal) {
        return mapper.toUserSummary(principal.getAppUser());
    }

    @GetMapping("/api/categories")
    public List<CategoryDto> categories() {
        return lookupService.listCategories();
    }

    @GetMapping("/api/teams")
    public List<TeamDto> teams() {
        return lookupService.listTeams();
    }

    @GetMapping("/api/agents")
    public List<UserSummaryDto> agents() {
        return lookupService.listAgents();
    }
}
