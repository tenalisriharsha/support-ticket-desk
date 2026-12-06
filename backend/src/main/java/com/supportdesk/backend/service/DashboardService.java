package com.supportdesk.backend.service;

import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketSla;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.repository.TicketRepository;
import com.supportdesk.backend.repository.TicketSlaRepository;
import com.supportdesk.backend.sla.BusinessHoursCalendar;
import com.supportdesk.backend.sla.SlaService;
import com.supportdesk.backend.sla.SlaStatus;
import com.supportdesk.backend.web.dto.DashboardDto;
import com.supportdesk.backend.web.dto.PriorityCountDto;
import com.supportdesk.backend.web.dto.SlaSummaryDto;
import com.supportdesk.backend.web.dto.StatusCountDto;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only aggregation for the manager dashboard: ticket counts by status/priority and
 * SLA compliance/average-time figures. SLA compliance and timing reuse the same
 * {@link SlaService} status logic and {@link BusinessHoursCalendar} the SLA engine itself
 * uses, so the dashboard never drifts from what a ticket's own SLA card shows.
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final List<TicketStatus> TERMINAL_STATUSES = List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED);

    private final TicketRepository ticketRepository;
    private final TicketSlaRepository ticketSlaRepository;
    private final SlaService slaService;
    private final BusinessHoursCalendar calendar;
    private final Clock clock;

    public DashboardService(
            TicketRepository ticketRepository,
            TicketSlaRepository ticketSlaRepository,
            SlaService slaService,
            BusinessHoursCalendar calendar,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.ticketSlaRepository = ticketSlaRepository;
        this.slaService = slaService;
        this.calendar = calendar;
        this.clock = clock;
    }

    public DashboardDto getSnapshot() {
        List<Ticket> tickets = ticketRepository.findAll();

        Map<TicketStatus, Long> byStatus = new EnumMap<>(TicketStatus.class);
        for (TicketStatus status : TicketStatus.values()) {
            byStatus.put(status, 0L);
        }
        Map<TicketPriority, Long> openByPriority = new EnumMap<>(TicketPriority.class);
        for (TicketPriority priority : TicketPriority.values()) {
            openByPriority.put(priority, 0L);
        }

        long openCount = 0;
        for (Ticket ticket : tickets) {
            byStatus.merge(ticket.getStatus(), 1L, Long::sum);
            if (!TERMINAL_STATUSES.contains(ticket.getStatus())) {
                openCount++;
                openByPriority.merge(ticket.getPriority(), 1L, Long::sum);
            }
        }

        List<StatusCountDto> ticketsByStatus = byStatus.entrySet().stream()
                .map(e -> new StatusCountDto(e.getKey(), e.getValue()))
                .toList();
        List<PriorityCountDto> openTicketsByPriority = openByPriority.entrySet().stream()
                .map(e -> new PriorityCountDto(e.getKey(), e.getValue()))
                .toList();

        Instant now = clock.instant();
        List<TicketSla> slas = ticketSlaRepository.findAllWithTicket();

        long breachedCount = 0;
        long firstResponseSamples = 0;
        long firstResponseMinutesSum = 0;
        long resolutionSamples = 0;
        long resolutionMinutesSum = 0;

        for (TicketSla sla : slas) {
            SlaSummaryDto summary = slaService.buildSummary(sla, now);
            if (summary.firstResponseStatus() == SlaStatus.BREACHED || summary.resolutionStatus() == SlaStatus.BREACHED) {
                breachedCount++;
            }
            if (sla.getFirstRespondedAt() != null) {
                firstResponseSamples++;
                firstResponseMinutesSum += calendar.businessMinutesBetween(sla.getTicket().getCreatedAt(), sla.getFirstRespondedAt());
            }
            if (sla.getResolvedAt() != null) {
                resolutionSamples++;
                resolutionMinutesSum += calendar.businessMinutesBetween(sla.getTicket().getCreatedAt(), sla.getResolvedAt());
            }
        }

        long slaTrackedCount = slas.size();
        double complianceRate = slaTrackedCount == 0 ? 100.0 : 100.0 * (slaTrackedCount - breachedCount) / slaTrackedCount;
        Double avgFirstResponseMinutes = firstResponseSamples == 0 ? null : (double) firstResponseMinutesSum / firstResponseSamples;
        Double avgResolutionMinutes = resolutionSamples == 0 ? null : (double) resolutionMinutesSum / resolutionSamples;

        return new DashboardDto(
                openCount,
                ticketsByStatus,
                openTicketsByPriority,
                slaTrackedCount,
                breachedCount,
                complianceRate,
                avgFirstResponseMinutes,
                avgResolutionMinutes);
    }
}
