package com.supportdesk.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketSla;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.repository.SlaPolicyRepository;
import com.supportdesk.backend.repository.TicketRepository;
import com.supportdesk.backend.repository.TicketSlaRepository;
import com.supportdesk.backend.sla.BusinessHoursCalendar;
import com.supportdesk.backend.sla.SlaService;
import com.supportdesk.backend.web.dto.DashboardDto;
import com.supportdesk.backend.web.dto.PriorityCountDto;
import com.supportdesk.backend.web.dto.StatusCountDto;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for the manager dashboard aggregation. {@link DashboardService} reuses
 * {@link SlaService#buildSummary} (unmocked, backed by a real {@link BusinessHoursCalendar})
 * so the dashboard's compliance/breach figures cannot drift from what a ticket's own SLA
 * card would show; these tests exercise that reuse with fixed instants rather than mocking
 * SLA status computation away.
 */
@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    private static final Instant MONDAY_NOON = Instant.parse("2026-01-05T12:00:00Z");

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private TicketSlaRepository ticketSlaRepository;

    @Mock
    private SlaPolicyRepository slaPolicyRepository;

    private DashboardService dashboardService;
    private final Clock clock = Clock.fixed(MONDAY_NOON, ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        BusinessHoursCalendar calendar = new BusinessHoursCalendar();
        SlaService slaService = new SlaService(slaPolicyRepository, ticketSlaRepository, calendar);
        dashboardService = new DashboardService(ticketRepository, ticketSlaRepository, slaService, calendar, clock);
    }

    private Ticket ticket(long id, TicketStatus status, TicketPriority priority, Instant createdAt) {
        Ticket t = new Ticket();
        t.setId(id);
        t.setStatus(status);
        t.setPriority(priority);
        t.setCreatedAt(createdAt);
        return t;
    }

    private TicketSla sla(Ticket ticket, Instant dueAt) {
        TicketSla sla = new TicketSla();
        sla.setTicket(ticket);
        sla.setFirstResponseDueAt(dueAt);
        sla.setResolutionDueAt(dueAt.plusSeconds(3600));
        sla.setFirstResponseTargetMinutes(60);
        sla.setResolutionTargetMinutes(480);
        sla.setWarningThresholdPercent(80);
        return sla;
    }

    private long countFor(List<StatusCountDto> rows, TicketStatus status) {
        return rows.stream().filter(r -> r.status() == status).findFirst().orElseThrow().count();
    }

    private long countFor(List<PriorityCountDto> rows, TicketPriority priority) {
        return rows.stream().filter(r -> r.priority() == priority).findFirst().orElseThrow().count();
    }

    @Test
    void getSnapshot_noTickets_returnsZeroCountsAndFullCompliance() {
        when(ticketRepository.findAll()).thenReturn(List.of());
        when(ticketSlaRepository.findAllWithTicket()).thenReturn(List.of());

        DashboardDto snapshot = dashboardService.getSnapshot();

        assertThat(snapshot.openTicketCount()).isZero();
        assertThat(snapshot.ticketsByStatus()).hasSize(5);
        assertThat(snapshot.ticketsByStatus()).allSatisfy(row -> assertThat(row.count()).isZero());
        assertThat(snapshot.openTicketsByPriority()).hasSize(4);
        assertThat(snapshot.openTicketsByPriority()).allSatisfy(row -> assertThat(row.count()).isZero());
        assertThat(snapshot.slaTrackedCount()).isZero();
        assertThat(snapshot.slaBreachedCount()).isZero();
        assertThat(snapshot.slaComplianceRate()).isEqualTo(100.0);
        assertThat(snapshot.avgFirstResponseMinutes()).isNull();
        assertThat(snapshot.avgResolutionMinutes()).isNull();
    }

    @Test
    void getSnapshot_countsByStatus_andOpenByPriorityExcludesTerminalStatuses() {
        List<Ticket> tickets = List.of(
                ticket(1, TicketStatus.NEW, TicketPriority.HIGH, MONDAY_NOON),
                ticket(2, TicketStatus.OPEN, TicketPriority.HIGH, MONDAY_NOON),
                ticket(3, TicketStatus.RESOLVED, TicketPriority.LOW, MONDAY_NOON),
                ticket(4, TicketStatus.CLOSED, TicketPriority.URGENT, MONDAY_NOON));
        when(ticketRepository.findAll()).thenReturn(tickets);
        when(ticketSlaRepository.findAllWithTicket()).thenReturn(List.of());

        DashboardDto snapshot = dashboardService.getSnapshot();

        assertThat(snapshot.openTicketCount()).isEqualTo(2);
        assertThat(countFor(snapshot.ticketsByStatus(), TicketStatus.NEW)).isEqualTo(1);
        assertThat(countFor(snapshot.ticketsByStatus(), TicketStatus.OPEN)).isEqualTo(1);
        assertThat(countFor(snapshot.ticketsByStatus(), TicketStatus.RESOLVED)).isEqualTo(1);
        assertThat(countFor(snapshot.ticketsByStatus(), TicketStatus.CLOSED)).isEqualTo(1);
        assertThat(countFor(snapshot.ticketsByStatus(), TicketStatus.PENDING_CUSTOMER)).isZero();
        // RESOLVED/CLOSED tickets are terminal, so their priorities (LOW, URGENT) must not
        // show up in the *open* tickets by priority breakdown.
        assertThat(countFor(snapshot.openTicketsByPriority(), TicketPriority.HIGH)).isEqualTo(2);
        assertThat(countFor(snapshot.openTicketsByPriority(), TicketPriority.LOW)).isZero();
        assertThat(countFor(snapshot.openTicketsByPriority(), TicketPriority.URGENT)).isZero();
    }

    @Test
    void getSnapshot_slaBreachedPastDueWithNoResponse_countsTowardBreachedAndLowersCompliance() {
        Ticket breachedTicket = ticket(1, TicketStatus.OPEN, TicketPriority.HIGH, MONDAY_NOON.minusSeconds(7200));
        TicketSla breached = sla(breachedTicket, MONDAY_NOON.minusSeconds(60)); // due date already passed

        Ticket onTrackTicket = ticket(2, TicketStatus.OPEN, TicketPriority.LOW, MONDAY_NOON);
        TicketSla onTrack = sla(onTrackTicket, MONDAY_NOON.plusSeconds(3600)); // due date far in the future

        when(ticketRepository.findAll()).thenReturn(List.of(breachedTicket, onTrackTicket));
        when(ticketSlaRepository.findAllWithTicket()).thenReturn(List.of(breached, onTrack));

        DashboardDto snapshot = dashboardService.getSnapshot();

        assertThat(snapshot.slaTrackedCount()).isEqualTo(2);
        assertThat(snapshot.slaBreachedCount()).isEqualTo(1);
        assertThat(snapshot.slaComplianceRate()).isEqualTo(50.0);
    }

    @Test
    void getSnapshot_averagesFirstResponseAndResolutionInBusinessMinutes_overRespondedSamplesOnly() {
        Instant mondayNine = Instant.parse("2026-01-05T09:00:00Z");
        Instant farFutureDueDate = mondayNine.plusSeconds(8 * 3600); // keeps due dates after "now" (clock fixed at noon)

        Ticket respondedTicket = ticket(1, TicketStatus.OPEN, TicketPriority.MEDIUM, mondayNine);
        TicketSla responded = sla(respondedTicket, farFutureDueDate);
        responded.setFirstRespondedAt(mondayNine.plusSeconds(30 * 60)); // 30 business minutes later

        Ticket resolvedTicket = ticket(2, TicketStatus.CLOSED, TicketPriority.MEDIUM, mondayNine);
        TicketSla resolved = sla(resolvedTicket, farFutureDueDate);
        resolved.setResolvedAt(mondayNine.plusSeconds(60 * 60)); // 60 business minutes later

        Ticket untouchedTicket = ticket(3, TicketStatus.NEW, TicketPriority.MEDIUM, mondayNine);
        TicketSla untouched = sla(untouchedTicket, farFutureDueDate);

        when(ticketRepository.findAll()).thenReturn(List.of(respondedTicket, resolvedTicket, untouchedTicket));
        when(ticketSlaRepository.findAllWithTicket()).thenReturn(List.of(responded, resolved, untouched));

        DashboardDto snapshot = dashboardService.getSnapshot();

        assertThat(snapshot.avgFirstResponseMinutes()).isEqualTo(30.0);
        assertThat(snapshot.avgResolutionMinutes()).isEqualTo(60.0);
    }
}
