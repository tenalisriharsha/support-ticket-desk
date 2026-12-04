package com.supportdesk.backend.service;

import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.repository.AppUserRepository;
import com.supportdesk.backend.repository.CategoryRepository;
import com.supportdesk.backend.repository.TeamRepository;
import com.supportdesk.backend.web.TicketMapper;
import com.supportdesk.backend.web.dto.CategoryDto;
import com.supportdesk.backend.web.dto.TeamDto;
import com.supportdesk.backend.web.dto.UserSummaryDto;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class LookupService {

    private final CategoryRepository categoryRepository;
    private final TeamRepository teamRepository;
    private final AppUserRepository appUserRepository;
    private final TicketMapper mapper;

    public LookupService(
            CategoryRepository categoryRepository,
            TeamRepository teamRepository,
            AppUserRepository appUserRepository,
            TicketMapper mapper) {
        this.categoryRepository = categoryRepository;
        this.teamRepository = teamRepository;
        this.appUserRepository = appUserRepository;
        this.mapper = mapper;
    }

    public List<CategoryDto> listCategories() {
        return categoryRepository.findAll().stream().map(mapper::toCategoryDto).toList();
    }

    public List<TeamDto> listTeams() {
        return teamRepository.findAll().stream().map(mapper::toTeamDto).toList();
    }

    public List<UserSummaryDto> listAgents() {
        return appUserRepository.findByRole(Role.AGENT).stream().map(mapper::toUserSummary).toList();
    }
}
