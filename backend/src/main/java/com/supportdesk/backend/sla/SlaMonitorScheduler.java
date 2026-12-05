package com.supportdesk.backend.sla;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.EscalationRule;
import com.supportdesk.backend.domain.Team;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketSla;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.repository.EscalationRuleRepository;
import com.supportdesk.backend.repository.TicketRepository;
import com.supportdesk.backend.repository.TicketSlaRepository;
import com.supportdesk.backend.service.ActivityLogService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Periodically scans open tickets, flags SLA breaches that happened since the last run,
 * and applies the escalation rule for that ticket's priority the first time it breaches
 * (either metric). Disable with {@code app.sla.scheduler.enabled=false}; the poll
 * interval defaults to a full minute so it never fires during a short test run.
 */
@Component
@ConditionalOnProperty(name = "app.sla.scheduler.enabled", matchIfMissing = true)
public class SlaMonitorScheduler {

    private static final List<TicketStatus> TERMINAL_STATUSES = List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED);

    private final TicketSlaRepository ticketSlaRepository;
    private final TicketRepository ticketRepository;
    private final EscalationRuleRepository escalationRuleRepository;
    private final ActivityLogService activityLogService;
    private final Clock clock;

    public SlaMonitorScheduler(
            TicketSlaRepository ticketSlaRepository,
            TicketRepository ticketRepository,
            EscalationRuleRepository escalationRuleRepository,
            ActivityLogService activityLogService,
            Clock clock) {
        this.ticketSlaRepository = ticketSlaRepository;
        this.ticketRepository = ticketRepository;
        this.escalationRuleRepository = escalationRuleRepository;
        this.activityLogService = activityLogService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.sla.scheduler.interval-ms:60000}")
    @Transactional
    public void monitor() {
        Instant now = clock.instant();
        for (TicketSla sla : ticketSlaRepository.findActiveForMonitoring(TERMINAL_STATUSES)) {
            evaluate(sla, now);
        }
    }

    private void evaluate(TicketSla sla, Instant now) {
        Ticket ticket = sla.getTicket();
        boolean paused = sla.getPausedAt() != null;

        if (!paused && sla.getFirstRespondedAt() == null && !sla.isFirstResponseBreached()
                && now.isAfter(sla.getFirstResponseDueAt())) {
            sla.setFirstResponseBreached(true);
            activityLogService.record(ticket, null, "SLA_BREACHED", "First-response SLA breached");
        }

        if (!paused && sla.getResolvedAt() == null && !sla.isResolutionBreached()
                && now.isAfter(sla.getResolutionDueAt())) {
            sla.setResolutionBreached(true);
            activityLogService.record(ticket, null, "SLA_BREACHED", "Resolution SLA breached");
        }

        if (!sla.isEscalated() && (sla.isFirstResponseBreached() || sla.isResolutionBreached())) {
            escalationRuleRepository.findByPriority(ticket.getPriority())
                    .filter(EscalationRule::isEnabled)
                    .ifPresent(rule -> applyEscalation(ticket, rule, now));
            sla.setEscalated(true);
        }

        ticketSlaRepository.save(sla);
    }

    private void applyEscalation(Ticket ticket, EscalationRule rule, Instant now) {
        Team team = ticket.getTeam();
        AppUser teamLead = team == null ? null : team.getTeamLead();
        StringBuilder details = new StringBuilder();
        boolean changed = false;

        if (rule.isRaisePriorityOnBreach()) {
            TicketPriority next = nextPriority(ticket.getPriority());
            if (next != ticket.getPriority()) {
                details.append("priority ").append(ticket.getPriority()).append(" -> ").append(next).append("; ");
                ticket.setPriority(next);
                changed = true;
            }
        }
        if (rule.isReassignToTeamLeadOnBreach() && teamLead != null) {
            details.append("reassigned to team lead ").append(teamLead.getFullName()).append("; ");
            ticket.setAssignee(teamLead);
            changed = true;
        }
        if (rule.isNotifyTeamLeadOnBreach() && teamLead != null) {
            details.append("notified team lead ").append(teamLead.getEmail()).append("; ");
        }

        if (changed) {
            ticket.setUpdatedAt(now);
            ticketRepository.save(ticket);
        }
        activityLogService.record(ticket, null, "ESCALATED",
                details.isEmpty() ? "No applicable escalation action configured" : details.toString().trim());
    }

    private TicketPriority nextPriority(TicketPriority priority) {
        return switch (priority) {
            case LOW -> TicketPriority.MEDIUM;
            case MEDIUM -> TicketPriority.HIGH;
            case HIGH -> TicketPriority.URGENT;
            case URGENT -> TicketPriority.URGENT;
        };
    }
}
