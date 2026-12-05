package com.supportdesk.backend.service;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Category;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.domain.Team;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.exception.ResourceNotFoundException;
import com.supportdesk.backend.repository.ActivityLogRepository;
import com.supportdesk.backend.repository.AppUserRepository;
import com.supportdesk.backend.repository.CategoryRepository;
import com.supportdesk.backend.repository.TeamRepository;
import com.supportdesk.backend.repository.TicketAttachmentRepository;
import com.supportdesk.backend.repository.TicketCommentRepository;
import com.supportdesk.backend.repository.TicketRepository;
import com.supportdesk.backend.repository.TicketSlaRepository;
import com.supportdesk.backend.repository.TicketSpecifications;
import com.supportdesk.backend.sla.SlaService;
import com.supportdesk.backend.web.TicketMapper;
import com.supportdesk.backend.web.dto.SlaSummaryDto;
import com.supportdesk.backend.web.dto.TicketCreateRequest;
import com.supportdesk.backend.web.dto.TicketDetailDto;
import com.supportdesk.backend.web.dto.TicketSummaryDto;
import com.supportdesk.backend.web.dto.TicketUpdateRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TicketService {

    private final TicketRepository ticketRepository;
    private final CategoryRepository categoryRepository;
    private final AppUserRepository appUserRepository;
    private final TeamRepository teamRepository;
    private final TicketCommentRepository ticketCommentRepository;
    private final TicketAttachmentRepository ticketAttachmentRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ActivityLogService activityLogService;
    private final TicketSlaRepository ticketSlaRepository;
    private final SlaService slaService;
    private final TicketMapper mapper;
    private final Clock clock;

    public TicketService(
            TicketRepository ticketRepository,
            CategoryRepository categoryRepository,
            AppUserRepository appUserRepository,
            TeamRepository teamRepository,
            TicketCommentRepository ticketCommentRepository,
            TicketAttachmentRepository ticketAttachmentRepository,
            ActivityLogRepository activityLogRepository,
            ActivityLogService activityLogService,
            TicketSlaRepository ticketSlaRepository,
            SlaService slaService,
            TicketMapper mapper,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.categoryRepository = categoryRepository;
        this.appUserRepository = appUserRepository;
        this.teamRepository = teamRepository;
        this.ticketCommentRepository = ticketCommentRepository;
        this.ticketAttachmentRepository = ticketAttachmentRepository;
        this.activityLogRepository = activityLogRepository;
        this.activityLogService = activityLogService;
        this.ticketSlaRepository = ticketSlaRepository;
        this.slaService = slaService;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<TicketSummaryDto> list(
            TicketStatus status,
            TicketPriority priority,
            Long categoryId,
            Long assigneeId,
            Long teamId,
            String search,
            AppUser currentUser,
            Pageable pageable) {
        Long effectiveRequesterId = currentUser.getRole() == Role.CUSTOMER ? currentUser.getId() : null;

        var spec = TicketSpecifications.withFilters(status, priority, categoryId, assigneeId, teamId, search);
        if (effectiveRequesterId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("requester").get("id"), effectiveRequesterId));
        }

        Page<Ticket> page = ticketRepository.findAll(spec, pageable);
        List<Long> ticketIds = page.getContent().stream().map(Ticket::getId).toList();
        Instant now = clock.instant();
        Map<Long, SlaSummaryDto> slaByTicketId = new HashMap<>();
        for (var sla : ticketSlaRepository.findByTicketIdIn(ticketIds)) {
            slaByTicketId.put(sla.getTicketId(), slaService.buildSummary(sla, now));
        }

        return page.map(ticket -> mapper.toSummary(ticket, slaByTicketId.get(ticket.getId())));
    }

    @Transactional(readOnly = true)
    public TicketDetailDto getById(Long id, AppUser currentUser) {
        Ticket ticket = findTicketOrThrow(id);
        assertCanView(ticket, currentUser);
        return toDetailDto(ticket, currentUser);
    }

    public TicketDetailDto create(TicketCreateRequest request, AppUser requester) {
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category " + request.categoryId() + " not found"));

        Ticket ticket = new Ticket();
        ticket.setTitle(request.title());
        ticket.setDescription(request.description());
        ticket.setPriority(request.priority());
        ticket.setStatus(TicketStatus.NEW);
        ticket.setCategory(category);
        ticket.setRequester(requester);
        ticket.setCreatedAt(clock.instant());
        ticket.setUpdatedAt(clock.instant());

        ticket = ticketRepository.save(ticket);
        slaService.createForTicket(ticket, ticket.getCreatedAt());
        activityLogService.record(ticket, requester, "CREATED", "Ticket created with priority " + ticket.getPriority());

        return toDetailDto(ticket, requester);
    }

    public TicketDetailDto update(Long id, TicketUpdateRequest request, AppUser actor) {
        Ticket ticket = findTicketOrThrow(id);

        if (ticket.getVersion() != request.version()) {
            throw new ObjectOptimisticLockingFailureException(Ticket.class, id);
        }

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category " + request.categoryId() + " not found"));

        TicketStatus oldStatus = ticket.getStatus();

        StringBuilder changeSummary = new StringBuilder();
        if (ticket.getStatus() != request.status()) {
            changeSummary.append("status ").append(ticket.getStatus()).append(" -> ").append(request.status()).append("; ");
        }
        if (!java.util.Objects.equals(ticket.getTitle(), request.title())) {
            changeSummary.append("title ").append(ticket.getTitle()).append(" -> ").append(request.title()).append("; ");
        }
        if (!java.util.Objects.equals(ticket.getDescription(), request.description())) {
            changeSummary.append("description updated; ");
        }
        if (ticket.getPriority() != request.priority()) {
            changeSummary.append("priority ").append(ticket.getPriority()).append(" -> ").append(request.priority()).append("; ");
        }
        if (!java.util.Objects.equals(idOf(ticket.getCategory()), request.categoryId())) {
            changeSummary.append("category ").append(idOf(ticket.getCategory())).append(" -> ").append(request.categoryId()).append("; ");
        }
        if (!java.util.Objects.equals(idOf(ticket.getTeam()), request.teamId())) {
            changeSummary.append("team ").append(idOf(ticket.getTeam())).append(" -> ").append(request.teamId()).append("; ");
        }

        AppUser newAssignee = null;
        if (request.assigneeId() != null) {
            newAssignee = appUserRepository.findById(request.assigneeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Agent " + request.assigneeId() + " not found"));
        }
        if (!java.util.Objects.equals(idOf(ticket.getAssignee()), request.assigneeId())) {
            changeSummary.append("assignee ").append(idOf(ticket.getAssignee())).append(" -> ").append(request.assigneeId()).append("; ");
        }

        Team newTeam = null;
        if (request.teamId() != null) {
            newTeam = teamRepository.findById(request.teamId())
                    .orElseThrow(() -> new ResourceNotFoundException("Team " + request.teamId() + " not found"));
        }

        ticket.setTitle(request.title());
        ticket.setDescription(request.description());
        ticket.setStatus(request.status());
        ticket.setPriority(request.priority());
        ticket.setCategory(category);
        ticket.setAssignee(newAssignee);
        ticket.setTeam(newTeam);
        ticket.setUpdatedAt(clock.instant());

        ticket = ticketRepository.saveAndFlush(ticket);

        if (oldStatus != request.status()) {
            ticketSlaRepository.findByTicketId(ticket.getId())
                    .ifPresent(sla -> slaService.handleStatusChange(sla, oldStatus, request.status(), clock.instant()));
        }

        if (!changeSummary.isEmpty()) {
            activityLogService.record(ticket, actor, "UPDATED", changeSummary.toString().trim());
        }

        return toDetailDto(ticket, actor);
    }

    private Long idOf(AppUser user) {
        return user == null ? null : user.getId();
    }

    private Long idOf(Category category) {
        return category == null ? null : category.getId();
    }

    private Long idOf(Team team) {
        return team == null ? null : team.getId();
    }

    private Ticket findTicketOrThrow(Long id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket " + id + " not found"));
    }

    private void assertCanView(Ticket ticket, AppUser currentUser) {
        if (currentUser.getRole() == Role.CUSTOMER
                && !ticket.getRequester().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You can only view your own tickets");
        }
    }

    private TicketDetailDto toDetailDto(Ticket ticket, AppUser currentUser) {
        boolean includeInternal = currentUser.getRole() != Role.CUSTOMER;
        List<com.supportdesk.backend.domain.TicketComment> comments =
                ticketCommentRepository.findByTicketIdOrderByCreatedAtAsc(ticket.getId());
        List<com.supportdesk.backend.domain.TicketAttachment> attachments =
                ticketAttachmentRepository.findByTicketIdOrderByCreatedAtAsc(ticket.getId());
        List<com.supportdesk.backend.domain.ActivityLog> activity =
                activityLogRepository.findByTicketIdOrderByCreatedAtAsc(ticket.getId());
        SlaSummaryDto sla = ticketSlaRepository.findByTicketId(ticket.getId())
                .map(s -> slaService.buildSummary(s, clock.instant()))
                .orElse(null);
        return mapper.toDetail(ticket, comments, attachments, activity, includeInternal, sla);
    }
}
