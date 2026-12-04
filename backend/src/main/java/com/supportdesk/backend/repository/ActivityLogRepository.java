package com.supportdesk.backend.repository;

import com.supportdesk.backend.domain.ActivityLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {

    List<ActivityLog> findByTicketIdOrderByCreatedAtAsc(Long ticketId);
}
