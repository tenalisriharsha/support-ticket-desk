package com.supportdesk.backend.sla;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for the periodic breach-detection/escalation job, run with mocked
 * repositories and a fixed {@link Clock} so breach timing is deterministic.
 */
@ExtendWith(MockitoExtension.class)
class SlaMonitorSchedulerTest {

    private static final Instant NOW = Instant.parse("2026-01-05T12:00:00Z");

    @Mock
    private TicketSlaRepository ticketSlaRepository;

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private EscalationRuleRepository escalationRuleRepository;

    @Mock
    private ActivityLogService activityLogService;

    private SlaMonitorScheduler scheduler;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        scheduler = new SlaMonitorScheduler(ticketSlaRepository, ticketRepository, escalationRuleRepository, activityLogService, clock);
    }

    private Team team(AppUser lead) {
        Team team = new Team();
        team.setId(1L);
        team.setName("Platform");
        team.setTeamLead(lead);
        return team;
    }

    private AppUser user(long id, String email, String fullName) {
        AppUser user = new AppUser();
        user.setId(id);
        user.setEmail(email);
        user.setFullName(fullName);
        return user;
    }

    private Ticket ticket(TicketPriority priority, Team team) {
        Ticket ticket = new Ticket();
        ticket.setId(100L);
        ticket.setPriority(priority);
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setTeam(team);
        return ticket;
    }

    private TicketSla sla(Ticket ticket) {
        TicketSla sla = new TicketSla();
        sla.setTicket(ticket);
        sla.setFirstResponseDueAt(NOW.plusSeconds(3600));
        sla.setResolutionDueAt(NOW.plusSeconds(7200));
        return sla;
    }

    private void stubActiveTickets(TicketSla... slas) {
        when(ticketSlaRepository.findActiveForMonitoring(any())).thenReturn(List.of(slas));
    }

    // --- breach detection ---

    @Test
    void monitor_flagsFirstResponseBreach_whenPastDueAndNotPaused() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);

        scheduler.monitor();

        assertThat(sla.isFirstResponseBreached()).isTrue();
        verify(activityLogService).record(any(Ticket.class), isNull(), eq("SLA_BREACHED"), anyString());
    }

    @Test
    void monitor_flagsResolutionBreach_whenPastDueAndNotPaused() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        sla.setResolutionDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);

        scheduler.monitor();

        assertThat(sla.isResolutionBreached()).isTrue();
    }

    @Test
    void monitor_doesNotFlagBreach_whenPaused() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        sla.setPausedAt(NOW.minusSeconds(120));
        stubActiveTickets(sla);

        scheduler.monitor();

        assertThat(sla.isFirstResponseBreached()).isFalse();
        verify(activityLogService, never()).record(any(), any(), eq("SLA_BREACHED"), anyString());
    }

    @Test
    void monitor_doesNotReflagAnAlreadyBreachedMetric() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        sla.setFirstResponseBreached(true);
        sla.setEscalated(true);
        stubActiveTickets(sla);

        scheduler.monitor();

        verify(activityLogService, never()).record(any(), any(), eq("SLA_BREACHED"), anyString());
    }

    @Test
    void monitor_notYetDue_doesNotBreach() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        stubActiveTickets(sla);

        scheduler.monitor();

        assertThat(sla.isFirstResponseBreached()).isFalse();
        assertThat(sla.isResolutionBreached()).isFalse();
    }

    @Test
    void monitor_persistsEverySlaItEvaluates() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        stubActiveTickets(sla);

        scheduler.monitor();

        verify(ticketSlaRepository, times(1)).save(sla);
    }

    @Test
    void monitor_processesEveryTicketReturnedByTheRepository() {
        TicketSla slaA = sla(ticket(TicketPriority.LOW, team(null)));
        slaA.getTicket().setId(1L);
        TicketSla slaB = sla(ticket(TicketPriority.LOW, team(null)));
        slaB.getTicket().setId(2L);
        slaA.setFirstResponseDueAt(NOW.minusSeconds(60));
        slaB.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(slaA, slaB);

        scheduler.monitor();

        assertThat(slaA.isFirstResponseBreached()).isTrue();
        assertThat(slaB.isFirstResponseBreached()).isTrue();
    }

    // --- escalation ---

    private EscalationRule rule(boolean enabled, boolean raise, boolean reassign, boolean notify) {
        EscalationRule rule = new EscalationRule();
        rule.setEnabled(enabled);
        rule.setRaisePriorityOnBreach(raise);
        rule.setReassignToTeamLeadOnBreach(reassign);
        rule.setNotifyTeamLeadOnBreach(notify);
        return rule;
    }

    @Test
    void monitor_firstBreach_marksSlaEscalatedEvenWhenNoRuleConfigured() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.LOW)).thenReturn(Optional.empty());

        scheduler.monitor();

        assertThat(sla.isEscalated()).isTrue();
        verify(activityLogService, never()).record(any(), any(), eq("ESCALATED"), anyString());
    }

    @Test
    void monitor_disabledRule_doesNotEscalateButStillMarksEscalated() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.LOW))
                .thenReturn(Optional.of(rule(false, true, true, true)));

        scheduler.monitor();

        assertThat(sla.isEscalated()).isTrue();
        verify(activityLogService, never()).record(any(), any(), eq("ESCALATED"), anyString());
        verify(ticketRepository, never()).save(any());
    }

    @Test
    void monitor_escalationAppliedOnlyOnceAcrossRepeatedRuns() {
        TicketSla sla = sla(ticket(TicketPriority.LOW, team(null)));
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.LOW))
                .thenReturn(Optional.of(rule(true, true, false, false)));

        scheduler.monitor();
        scheduler.monitor();

        verify(activityLogService, times(1)).record(any(), any(), eq("ESCALATED"), anyString());
    }

    @Test
    void monitor_raisePriorityOnBreach_movesToNextPriorityLevel() {
        Ticket ticket = ticket(TicketPriority.MEDIUM, team(null));
        TicketSla sla = sla(ticket);
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.MEDIUM))
                .thenReturn(Optional.of(rule(true, true, false, false)));

        scheduler.monitor();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.HIGH);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void monitor_raisePriorityOnBreach_urgentStaysUrgent() {
        Ticket ticket = ticket(TicketPriority.URGENT, team(null));
        TicketSla sla = sla(ticket);
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.URGENT))
                .thenReturn(Optional.of(rule(true, true, false, false)));

        scheduler.monitor();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.URGENT);
        // No change was actually made, so the ticket should not be re-saved for that reason alone.
        verify(ticketRepository, never()).save(any());
    }

    @Test
    void monitor_reassignToTeamLeadOnBreach_withLead_reassignsAndSaves() {
        AppUser lead = user(5L, "lead@test.local", "Lee Ad");
        Ticket ticket = ticket(TicketPriority.LOW, team(lead));
        TicketSla sla = sla(ticket);
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.LOW))
                .thenReturn(Optional.of(rule(true, false, true, false)));

        scheduler.monitor();

        assertThat(ticket.getAssignee()).isEqualTo(lead);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void monitor_reassignToTeamLeadOnBreach_withoutLead_isNoOp() {
        Ticket ticket = ticket(TicketPriority.LOW, team(null));
        TicketSla sla = sla(ticket);
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.LOW))
                .thenReturn(Optional.of(rule(true, false, true, false)));

        scheduler.monitor();

        assertThat(ticket.getAssignee()).isNull();
        verify(ticketRepository, never()).save(any());
        verify(activityLogService).record(any(Ticket.class), isNull(), eq("ESCALATED"), anyString());
    }

    @Test
    void monitor_reassignToTeamLeadOnBreach_withNoTeamAtAll_isNoOp() {
        Ticket ticket = ticket(TicketPriority.LOW, null);
        TicketSla sla = sla(ticket);
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.LOW))
                .thenReturn(Optional.of(rule(true, false, true, false)));

        scheduler.monitor();

        assertThat(ticket.getAssignee()).isNull();
        verify(ticketRepository, never()).save(any());
    }

    @Test
    void monitor_notifyTeamLeadOnBreach_doesNotMutateTheTicket() {
        AppUser lead = user(5L, "lead@test.local", "Lee Ad");
        Ticket ticket = ticket(TicketPriority.LOW, team(lead));
        TicketSla sla = sla(ticket);
        sla.setFirstResponseDueAt(NOW.minusSeconds(60));
        stubActiveTickets(sla);
        when(escalationRuleRepository.findByPriority(TicketPriority.LOW))
                .thenReturn(Optional.of(rule(true, false, false, true)));

        scheduler.monitor();

        assertThat(ticket.getAssignee()).isNull();
        verify(ticketRepository, never()).save(any());
        verify(activityLogService).record(any(Ticket.class), isNull(), eq("ESCALATED"), anyString());
    }
}
