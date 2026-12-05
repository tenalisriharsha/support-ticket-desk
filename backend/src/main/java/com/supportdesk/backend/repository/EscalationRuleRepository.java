package com.supportdesk.backend.repository;

import com.supportdesk.backend.domain.EscalationRule;
import com.supportdesk.backend.domain.TicketPriority;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EscalationRuleRepository extends JpaRepository<EscalationRule, Long> {

    Optional<EscalationRule> findByPriority(TicketPriority priority);
}
