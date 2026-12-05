package com.supportdesk.backend.sla;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.supportdesk.backend.domain.SlaPolicy;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketSla;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.repository.SlaPolicyRepository;
import com.supportdesk.backend.repository.TicketSlaRepository;
import com.supportdesk.backend.web.dto.SlaSummaryDto;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for the SLA lifecycle logic. {@link SlaService} takes every Instant
 * explicitly rather than reading an injected Clock, so these run against a real
 * {@link BusinessHoursCalendar} with fixed instants instead of a Spring context.
 */
@ExtendWith(MockitoExtension.class)
class SlaServiceTest {

    @Mock
    private SlaPolicyRepository slaPolicyRepository;

    @Mock
    private TicketSlaRepository ticketSlaRepository;

    private SlaService slaService;

    private static Instant at(String isoLocalDateTime) {
        return Instant.parse(isoLocalDateTime + "Z");
    }

    @BeforeEach
    void setUp() {
        slaService = new SlaService(slaPolicyRepository, ticketSlaRepository, new BusinessHoursCalendar());
        lenient().when(ticketSlaRepository.save(any(TicketSla.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private SlaPolicy policy(TicketPriority priority, int firstResponseMinutes, int resolutionMinutes, int warningThresholdPercent) {
        SlaPolicy policy = new SlaPolicy();
        policy.setPriority(priority);
        policy.setFirstResponseMinutes(firstResponseMinutes);
        policy.setResolutionMinutes(resolutionMinutes);
        policy.setWarningThresholdPercent(warningThresholdPercent);
        return policy;
    }

    private Ticket ticket(TicketPriority priority) {
        Ticket ticket = new Ticket();
        ticket.setId(1L);
        ticket.setPriority(priority);
        return ticket;
    }

    // --- createForTicket ---

    @Test
    void createForTicket_noPolicyForPriority_returnsNullWithoutSaving() {
        when(slaPolicyRepository.findByPriority(TicketPriority.LOW)).thenReturn(Optional.empty());

        TicketSla result = slaService.createForTicket(ticket(TicketPriority.LOW), at("2026-01-05T09:00:00"));

        assertThat(result).isNull();
        verify(ticketSlaRepository, never()).save(any());
    }

    @Test
    void createForTicket_withPolicy_copiesTargetsAndComputesBusinessHoursDueDates() {
        when(slaPolicyRepository.findByPriority(TicketPriority.HIGH))
                .thenReturn(Optional.of(policy(TicketPriority.HIGH, 30, 480, 80)));
        Instant createdAt = at("2026-01-05T09:00:00"); // Monday 09:00

        TicketSla sla = slaService.createForTicket(ticket(TicketPriority.HIGH), createdAt);

        assertThat(sla.getFirstResponseTargetMinutes()).isEqualTo(30);
        assertThat(sla.getResolutionTargetMinutes()).isEqualTo(480);
        assertThat(sla.getWarningThresholdPercent()).isEqualTo(80);
        assertThat(sla.getFirstResponseDueAt()).isEqualTo(at("2026-01-05T09:30:00"));
        assertThat(sla.getResolutionDueAt()).isEqualTo(at("2026-01-05T17:00:00"));
    }

    // --- handleStatusChange: pause / resume ---

    @Test
    void handleStatusChange_enteringPendingCustomer_recordsPauseInstant() {
        TicketSla sla = new TicketSla();
        Instant pausedAt = at("2026-01-05T10:00:00");

        slaService.handleStatusChange(sla, TicketStatus.OPEN, TicketStatus.PENDING_CUSTOMER, pausedAt);

        assertThat(sla.getPausedAt()).isEqualTo(pausedAt);
    }

    @Test
    void handleStatusChange_leavingPendingCustomer_shiftsBothDueDatesByPausedBusinessMinutes() {
        TicketSla sla = new TicketSla();
        sla.setPausedAt(at("2026-01-05T10:00:00"));
        sla.setFirstResponseDueAt(at("2026-01-05T10:30:00"));
        sla.setResolutionDueAt(at("2026-01-05T15:00:00"));

        slaService.handleStatusChange(sla, TicketStatus.PENDING_CUSTOMER, TicketStatus.OPEN, at("2026-01-05T11:00:00"));

        assertThat(sla.getPausedAt()).isNull();
        assertThat(sla.getFirstResponseDueAt()).isEqualTo(at("2026-01-05T11:30:00"));
        assertThat(sla.getResolutionDueAt()).isEqualTo(at("2026-01-05T16:00:00"));
    }

    @Test
    void handleStatusChange_leavingPendingCustomer_doesNotShiftADueDateAlreadyMet() {
        TicketSla sla = new TicketSla();
        sla.setPausedAt(at("2026-01-05T10:00:00"));
        sla.setFirstResponseDueAt(at("2026-01-05T10:30:00"));
        sla.setFirstRespondedAt(at("2026-01-05T09:45:00"));
        sla.setResolutionDueAt(at("2026-01-05T15:00:00"));

        slaService.handleStatusChange(sla, TicketStatus.PENDING_CUSTOMER, TicketStatus.OPEN, at("2026-01-05T11:00:00"));

        assertThat(sla.getFirstResponseDueAt()).isEqualTo(at("2026-01-05T10:30:00"));
        assertThat(sla.getResolutionDueAt()).isEqualTo(at("2026-01-05T16:00:00"));
    }

    // --- handleStatusChange: terminal transitions ---

    @Test
    void handleStatusChange_enteringTerminalStatus_recordsResolvedAt() {
        TicketSla sla = new TicketSla();
        sla.setResolutionDueAt(at("2026-01-05T17:00:00"));
        Instant resolvedAt = at("2026-01-05T12:00:00");

        slaService.handleStatusChange(sla, TicketStatus.OPEN, TicketStatus.RESOLVED, resolvedAt);

        assertThat(sla.getResolvedAt()).isEqualTo(resolvedAt);
        assertThat(sla.isResolutionBreached()).isFalse();
    }

    @Test
    void handleStatusChange_enteringTerminalStatusAfterDueDate_flagsResolutionBreach() {
        TicketSla sla = new TicketSla();
        sla.setResolutionDueAt(at("2026-01-05T10:00:00"));

        slaService.handleStatusChange(sla, TicketStatus.OPEN, TicketStatus.RESOLVED, at("2026-01-05T12:00:00"));

        assertThat(sla.isResolutionBreached()).isTrue();
    }

    @Test
    void handleStatusChange_terminalToTerminal_doesNotOverwriteAlreadyRecordedResolvedAt() {
        TicketSla sla = new TicketSla();
        sla.setResolutionDueAt(at("2026-01-05T17:00:00"));
        Instant firstResolved = at("2026-01-05T12:00:00");
        sla.setResolvedAt(firstResolved);

        slaService.handleStatusChange(sla, TicketStatus.RESOLVED, TicketStatus.CLOSED, at("2026-01-05T13:00:00"));

        assertThat(sla.getResolvedAt()).isEqualTo(firstResolved);
    }

    @Test
    void handleStatusChange_leavingTerminalStatus_clearsResolvedAt() {
        TicketSla sla = new TicketSla();
        sla.setResolvedAt(at("2026-01-05T12:00:00"));

        slaService.handleStatusChange(sla, TicketStatus.RESOLVED, TicketStatus.OPEN, at("2026-01-05T13:00:00"));

        assertThat(sla.getResolvedAt()).isNull();
    }

    // --- recordFirstResponseIfNeeded ---

    @Test
    void recordFirstResponseIfNeeded_firstCall_setsFirstRespondedAt() {
        TicketSla sla = new TicketSla();
        sla.setFirstResponseDueAt(at("2026-01-05T10:00:00"));
        Instant respondedAt = at("2026-01-05T09:30:00");

        slaService.recordFirstResponseIfNeeded(sla, respondedAt);

        assertThat(sla.getFirstRespondedAt()).isEqualTo(respondedAt);
        assertThat(sla.isFirstResponseBreached()).isFalse();
    }

    @Test
    void recordFirstResponseIfNeeded_afterDueDate_flagsBreach() {
        TicketSla sla = new TicketSla();
        sla.setFirstResponseDueAt(at("2026-01-05T09:00:00"));

        slaService.recordFirstResponseIfNeeded(sla, at("2026-01-05T09:30:00"));

        assertThat(sla.isFirstResponseBreached()).isTrue();
    }

    @Test
    void recordFirstResponseIfNeeded_calledTwice_keepsTheFirstTimestamp() {
        TicketSla sla = new TicketSla();
        sla.setFirstResponseDueAt(at("2026-01-05T10:00:00"));
        Instant firstResponse = at("2026-01-05T09:15:00");
        slaService.recordFirstResponseIfNeeded(sla, firstResponse);

        slaService.recordFirstResponseIfNeeded(sla, at("2026-01-05T11:00:00"));

        assertThat(sla.getFirstRespondedAt()).isEqualTo(firstResponse);
        assertThat(sla.isFirstResponseBreached()).isFalse();
    }

    // --- computeStatus precedence ---

    @Test
    void computeStatus_recordedBreach_winsEvenWhenAlsoPausedOrCompleted() {
        Instant now = at("2026-01-05T09:00:00");
        Instant dueAt = at("2026-01-05T10:00:00");
        SlaStatus status = SlaService.computeStatus(now, dueAt, now.minusSeconds(1), true, true, 60, 80);
        assertThat(status).isEqualTo(SlaStatus.BREACHED);
    }

    @Test
    void computeStatus_pastDueWithNoCompletion_isLiveBreach() {
        Instant dueAt = at("2026-01-05T09:00:00");
        Instant now = at("2026-01-05T09:01:00");
        SlaStatus status = SlaService.computeStatus(now, dueAt, null, false, false, 60, 80);
        assertThat(status).isEqualTo(SlaStatus.BREACHED);
    }

    @Test
    void computeStatus_completedBeforeDueAndNotBreached_isMet() {
        Instant dueAt = at("2026-01-05T10:00:00");
        Instant completedAt = at("2026-01-05T09:30:00");
        SlaStatus status = SlaService.computeStatus(completedAt, dueAt, completedAt, false, false, 60, 80);
        assertThat(status).isEqualTo(SlaStatus.MET);
    }

    @Test
    void computeStatus_completedBeatsPausedWhenNotBreached() {
        Instant dueAt = at("2026-01-05T10:00:00");
        Instant completedAt = at("2026-01-05T09:30:00");
        SlaStatus status = SlaService.computeStatus(completedAt, dueAt, completedAt, false, true, 60, 80);
        assertThat(status).isEqualTo(SlaStatus.MET);
    }

    @Test
    void computeStatus_pausedBeforeDueAndNotCompleted_isPaused() {
        Instant now = at("2026-01-05T09:00:00");
        Instant dueAt = at("2026-01-05T10:00:00");
        SlaStatus status = SlaService.computeStatus(now, dueAt, null, false, true, 60, 80);
        assertThat(status).isEqualTo(SlaStatus.PAUSED);
    }

    @Test
    void computeStatus_withinWarningWindow_isWarning() {
        // target 100 minutes, 80% warning threshold -> warning window is the last 20 minutes.
        Instant dueAt = at("2026-01-05T10:00:00");
        Instant now = at("2026-01-05T09:45:00"); // 15 minutes before due, inside the 20-minute window
        SlaStatus status = SlaService.computeStatus(now, dueAt, null, false, false, 100, 80);
        assertThat(status).isEqualTo(SlaStatus.WARNING);
    }

    @Test
    void computeStatus_outsideWarningWindow_isOnTrack() {
        Instant dueAt = at("2026-01-05T10:00:00");
        Instant now = at("2026-01-05T09:30:00"); // 30 minutes before due, outside the 20-minute window
        SlaStatus status = SlaService.computeStatus(now, dueAt, null, false, false, 100, 80);
        assertThat(status).isEqualTo(SlaStatus.ON_TRACK);
    }

    // --- buildSummary wiring ---

    @Test
    void buildSummary_reflectsPausedAndEscalatedFlagsAndPerMetricStatuses() {
        TicketSla sla = new TicketSla();
        sla.setFirstResponseDueAt(at("2026-01-05T10:00:00"));
        sla.setResolutionDueAt(at("2026-01-05T15:00:00"));
        sla.setFirstResponseTargetMinutes(60);
        sla.setResolutionTargetMinutes(360);
        sla.setWarningThresholdPercent(80);
        sla.setPausedAt(at("2026-01-05T09:00:00"));
        sla.setEscalated(true);

        SlaSummaryDto summary = slaService.buildSummary(sla, at("2026-01-05T09:30:00"));

        assertThat(summary.paused()).isTrue();
        assertThat(summary.escalated()).isTrue();
        assertThat(summary.firstResponseStatus()).isEqualTo(SlaStatus.PAUSED);
        assertThat(summary.resolutionStatus()).isEqualTo(SlaStatus.PAUSED);
    }
}
