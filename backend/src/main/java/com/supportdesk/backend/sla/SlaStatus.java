package com.supportdesk.backend.sla;

/** Live SLA state for a single metric (first response or resolution) on a ticket. */
public enum SlaStatus {
    ON_TRACK,
    WARNING,
    PAUSED,
    BREACHED,
    MET
}
