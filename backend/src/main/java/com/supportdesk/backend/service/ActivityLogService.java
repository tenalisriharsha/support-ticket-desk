package com.supportdesk.backend.service;

import com.supportdesk.backend.domain.ActivityLog;
import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.repository.ActivityLogRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;

@Service
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;
    private final Clock clock;

    public ActivityLogService(ActivityLogRepository activityLogRepository, Clock clock) {
        this.activityLogRepository = activityLogRepository;
        this.clock = clock;
    }

    public void record(Ticket ticket, AppUser actor, String action, String details) {
        ActivityLog log = new ActivityLog();
        log.setTicket(ticket);
        log.setActor(actor);
        log.setAction(action);
        log.setDetails(details);
        log.setCreatedAt(clock.instant());
        activityLogRepository.save(log);
    }
}
