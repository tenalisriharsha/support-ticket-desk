package com.supportdesk.backend.repository;

import com.supportdesk.backend.domain.TicketSla;
import com.supportdesk.backend.domain.TicketStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketSlaRepository extends JpaRepository<TicketSla, Long> {

    Optional<TicketSla> findByTicketId(Long ticketId);

    List<TicketSla> findByTicketIdIn(Collection<Long> ticketIds);

    @Query("SELECT ts FROM TicketSla ts JOIN FETCH ts.ticket")
    List<TicketSla> findAllWithTicket();

    @Query("""
            SELECT ts FROM TicketSla ts
            JOIN FETCH ts.ticket t
            LEFT JOIN FETCH t.team tm
            LEFT JOIN FETCH tm.teamLead
            WHERE t.status NOT IN :terminalStatuses
            """)
    List<TicketSla> findActiveForMonitoring(@Param("terminalStatuses") Collection<TicketStatus> terminalStatuses);
}
