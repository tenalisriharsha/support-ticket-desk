package com.supportdesk.backend.sla;

import com.supportdesk.backend.domain.SlaPolicy;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketSla;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.repository.SlaPolicyRepository;
import com.supportdesk.backend.repository.TicketSlaRepository;
import com.supportdesk.backend.web.dto.SlaSummaryDto;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Owns the SLA lifecycle for a single ticket: creating the tracking row from the policy
 * in effect, pausing/resuming the clock while a ticket is {@code PENDING_CUSTOMER},
 * recording first response and resolution, and building the live status shown in the UI.
 * All instants are passed in explicitly (rather than read from a {@code Clock} here) so
 * callers seeding historical demo data and the scheduled monitor can share this logic.
 */
@Service
public class SlaService {

    private final SlaPolicyRepository slaPolicyRepository;
    private final TicketSlaRepository ticketSlaRepository;
    private final BusinessHoursCalendar calendar;

    public SlaService(
            SlaPolicyRepository slaPolicyRepository,
            TicketSlaRepository ticketSlaRepository,
            BusinessHoursCalendar calendar) {
        this.slaPolicyRepository = slaPolicyRepository;
        this.ticketSlaRepository = ticketSlaRepository;
        this.calendar = calendar;
    }

    /** Creates the SLA tracking row for a newly created ticket, or does nothing if no policy exists for its priority. */
    public TicketSla createForTicket(Ticket ticket, Instant createdAt) {
        SlaPolicy policy = slaPolicyRepository.findByPriority(ticket.getPriority()).orElse(null);
        if (policy == null) {
            return null;
        }

        TicketSla sla = new TicketSla();
        sla.setTicket(ticket);
        sla.setFirstResponseTargetMinutes(policy.getFirstResponseMinutes());
        sla.setResolutionTargetMinutes(policy.getResolutionMinutes());
        sla.setWarningThresholdPercent(policy.getWarningThresholdPercent());
        sla.setFirstResponseDueAt(calendar.addBusinessMinutes(createdAt, policy.getFirstResponseMinutes()));
        sla.setResolutionDueAt(calendar.addBusinessMinutes(createdAt, policy.getResolutionMinutes()));
        return ticketSlaRepository.save(sla);
    }

    /**
     * Applies the effects of a ticket status transition: pausing/resuming the clock around
     * {@code PENDING_CUSTOMER}, and recording/clearing resolution when the ticket enters or
     * leaves a terminal status (RESOLVED/CLOSED).
     */
    public void handleStatusChange(TicketSla sla, TicketStatus oldStatus, TicketStatus newStatus, Instant at) {
        boolean wasPending = oldStatus == TicketStatus.PENDING_CUSTOMER;
        boolean isPending = newStatus == TicketStatus.PENDING_CUSTOMER;

        if (!wasPending && isPending) {
            sla.setPausedAt(at);
        } else if (wasPending && !isPending && sla.getPausedAt() != null) {
            long pausedBusinessMinutes = calendar.businessMinutesBetween(sla.getPausedAt(), at);
            if (sla.getFirstRespondedAt() == null) {
                sla.setFirstResponseDueAt(calendar.addBusinessMinutes(sla.getFirstResponseDueAt(), pausedBusinessMinutes));
            }
            if (sla.getResolvedAt() == null) {
                sla.setResolutionDueAt(calendar.addBusinessMinutes(sla.getResolutionDueAt(), pausedBusinessMinutes));
            }
            sla.setPausedAt(null);
        }

        boolean wasTerminal = isTerminal(oldStatus);
        boolean isTerminalNow = isTerminal(newStatus);
        if (!wasTerminal && isTerminalNow && sla.getResolvedAt() == null) {
            sla.setResolvedAt(at);
            if (at.isAfter(sla.getResolutionDueAt())) {
                sla.setResolutionBreached(true);
            }
        } else if (wasTerminal && !isTerminalNow) {
            sla.setResolvedAt(null);
        }

        ticketSlaRepository.save(sla);
    }

    /** Records the first non-customer response on a ticket, if one hasn't already been recorded. */
    public void recordFirstResponseIfNeeded(TicketSla sla, Instant at) {
        if (sla.getFirstRespondedAt() != null) {
            return;
        }
        sla.setFirstRespondedAt(at);
        if (at.isAfter(sla.getFirstResponseDueAt())) {
            sla.setFirstResponseBreached(true);
        }
        ticketSlaRepository.save(sla);
    }

    public SlaSummaryDto buildSummary(TicketSla sla, Instant now) {
        boolean paused = sla.getPausedAt() != null;
        SlaStatus firstResponseStatus = computeStatus(now, sla.getFirstResponseDueAt(), sla.getFirstRespondedAt(),
                sla.isFirstResponseBreached(), paused, sla.getFirstResponseTargetMinutes(), sla.getWarningThresholdPercent());
        SlaStatus resolutionStatus = computeStatus(now, sla.getResolutionDueAt(), sla.getResolvedAt(),
                sla.isResolutionBreached(), paused, sla.getResolutionTargetMinutes(), sla.getWarningThresholdPercent());

        return new SlaSummaryDto(
                sla.getFirstResponseDueAt(),
                sla.getFirstRespondedAt(),
                firstResponseStatus,
                sla.getResolutionDueAt(),
                sla.getResolvedAt(),
                resolutionStatus,
                paused,
                sla.isEscalated());
    }

    /**
     * Precedence: a recorded (or live-detected) breach always wins, even if the ticket is now
     * paused or was later completed; otherwise completed beats paused beats the warning window.
     */
    static SlaStatus computeStatus(
            Instant now,
            Instant dueAt,
            Instant completedAt,
            boolean breached,
            boolean paused,
            int targetMinutes,
            int warningThresholdPercent) {
        if (breached || (completedAt == null && now.isAfter(dueAt))) {
            return SlaStatus.BREACHED;
        }
        if (completedAt != null) {
            return SlaStatus.MET;
        }
        if (paused) {
            return SlaStatus.PAUSED;
        }
        long warningWindowMinutes = Math.round(targetMinutes * (100 - warningThresholdPercent) / 100.0);
        boolean withinWarningWindow = !now.isBefore(dueAt.minus(Duration.ofMinutes(warningWindowMinutes)));
        return withinWarningWindow ? SlaStatus.WARNING : SlaStatus.ON_TRACK;
    }

    private boolean isTerminal(TicketStatus status) {
        return status == TicketStatus.RESOLVED || status == TicketStatus.CLOSED;
    }
}
