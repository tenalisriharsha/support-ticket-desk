package com.supportdesk.backend.repository;

import com.supportdesk.backend.domain.SlaPolicy;
import com.supportdesk.backend.domain.TicketPriority;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, Long> {

    Optional<SlaPolicy> findByPriority(TicketPriority priority);
}
