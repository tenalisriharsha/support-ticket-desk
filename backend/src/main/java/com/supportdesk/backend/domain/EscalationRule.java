package com.supportdesk.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * One row per priority (seeded once, never created/deleted from the API), edited by
 * managers to control what the SLA scheduler does the first time a ticket of that
 * priority breaches either its first-response or resolution target.
 */
@Entity
@Table(name = "escalation_rule")
public class EscalationRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true, length = 20)
    private TicketPriority priority;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "raise_priority_on_breach", nullable = false)
    private boolean raisePriorityOnBreach;

    @Column(name = "reassign_to_team_lead_on_breach", nullable = false)
    private boolean reassignToTeamLeadOnBreach;

    @Column(name = "notify_team_lead_on_breach", nullable = false)
    private boolean notifyTeamLeadOnBreach;

    @Version
    @Column(nullable = false)
    private long version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public TicketPriority getPriority() {
        return priority;
    }

    public void setPriority(TicketPriority priority) {
        this.priority = priority;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isRaisePriorityOnBreach() {
        return raisePriorityOnBreach;
    }

    public void setRaisePriorityOnBreach(boolean raisePriorityOnBreach) {
        this.raisePriorityOnBreach = raisePriorityOnBreach;
    }

    public boolean isReassignToTeamLeadOnBreach() {
        return reassignToTeamLeadOnBreach;
    }

    public void setReassignToTeamLeadOnBreach(boolean reassignToTeamLeadOnBreach) {
        this.reassignToTeamLeadOnBreach = reassignToTeamLeadOnBreach;
    }

    public boolean isNotifyTeamLeadOnBreach() {
        return notifyTeamLeadOnBreach;
    }

    public void setNotifyTeamLeadOnBreach(boolean notifyTeamLeadOnBreach) {
        this.notifyTeamLeadOnBreach = notifyTeamLeadOnBreach;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
