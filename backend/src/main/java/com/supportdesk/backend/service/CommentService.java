package com.supportdesk.backend.service;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketComment;
import com.supportdesk.backend.exception.ResourceNotFoundException;
import com.supportdesk.backend.repository.TicketCommentRepository;
import com.supportdesk.backend.repository.TicketRepository;
import com.supportdesk.backend.repository.TicketSlaRepository;
import com.supportdesk.backend.sla.SlaService;
import com.supportdesk.backend.web.TicketMapper;
import com.supportdesk.backend.web.dto.CommentCreateRequest;
import com.supportdesk.backend.web.dto.CommentDto;
import java.time.Clock;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CommentService {

    private final TicketRepository ticketRepository;
    private final TicketCommentRepository ticketCommentRepository;
    private final ActivityLogService activityLogService;
    private final TicketSlaRepository ticketSlaRepository;
    private final SlaService slaService;
    private final TicketMapper mapper;
    private final Clock clock;

    public CommentService(
            TicketRepository ticketRepository,
            TicketCommentRepository ticketCommentRepository,
            ActivityLogService activityLogService,
            TicketSlaRepository ticketSlaRepository,
            SlaService slaService,
            TicketMapper mapper,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.ticketCommentRepository = ticketCommentRepository;
        this.activityLogService = activityLogService;
        this.ticketSlaRepository = ticketSlaRepository;
        this.slaService = slaService;
        this.mapper = mapper;
        this.clock = clock;
    }

    public CommentDto addComment(Long ticketId, CommentCreateRequest request, AppUser author) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket " + ticketId + " not found"));

        if (author.getRole() == Role.CUSTOMER) {
            if (!ticket.getRequester().getId().equals(author.getId())) {
                throw new AccessDeniedException("You can only comment on your own tickets");
            }
            if (request.internal()) {
                throw new AccessDeniedException("Customers cannot post internal notes");
            }
        }

        TicketComment comment = new TicketComment();
        comment.setTicket(ticket);
        comment.setAuthor(author);
        comment.setBody(request.body());
        comment.setInternal(request.internal());
        comment.setCreatedAt(clock.instant());

        comment = ticketCommentRepository.save(comment);
        activityLogService.record(ticket, author, request.internal() ? "INTERNAL_NOTE_ADDED" : "COMMENTED", null);

        if (author.getRole() != Role.CUSTOMER) {
            ticketSlaRepository.findByTicketId(ticket.getId())
                    .ifPresent(sla -> slaService.recordFirstResponseIfNeeded(sla, clock.instant()));
        }

        return mapper.toCommentDto(comment);
    }
}
