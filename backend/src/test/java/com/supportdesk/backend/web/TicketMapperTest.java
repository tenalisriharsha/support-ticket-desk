package com.supportdesk.backend.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.supportdesk.backend.domain.ActivityLog;
import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Category;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.domain.Team;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketComment;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.web.dto.TicketDetailDto;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Plain-object unit tests for the mapper's internal-comment filtering, which is
 * the mechanism the rest of the app relies on to keep customers from ever seeing
 * agent-only notes. No Spring context needed.
 */
class TicketMapperTest {

    private final TicketMapper mapper = new TicketMapper();

    private AppUser user(long id, String email, Role role) {
        AppUser user = new AppUser();
        user.setId(id);
        user.setEmail(email);
        user.setFullName(email);
        user.setRole(role);
        user.setCreatedAt(Instant.EPOCH);
        return user;
    }

    private Ticket ticket(AppUser requester) {
        Category category = new Category();
        category.setId(1L);
        category.setName("General");

        Ticket ticket = new Ticket();
        ticket.setId(10L);
        ticket.setTitle("Title");
        ticket.setDescription("Description");
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setPriority(TicketPriority.LOW);
        ticket.setCategory(category);
        ticket.setRequester(requester);
        ticket.setCreatedAt(Instant.EPOCH);
        ticket.setUpdatedAt(Instant.EPOCH);
        return ticket;
    }

    private TicketComment comment(Ticket ticket, AppUser author, boolean internal) {
        TicketComment comment = new TicketComment();
        comment.setId(internal ? 2L : 1L);
        comment.setTicket(ticket);
        comment.setAuthor(author);
        comment.setBody(internal ? "internal note" : "public reply");
        comment.setInternal(internal);
        comment.setCreatedAt(Instant.EPOCH);
        return comment;
    }

    @Test
    void toDetail_excludesInternalCommentsWhenNotIncluded() {
        AppUser requester = user(1L, "customer@test.local", Role.CUSTOMER);
        AppUser agent = user(2L, "agent@test.local", Role.AGENT);
        Ticket ticket = ticket(requester);
        List<TicketComment> comments = List.of(comment(ticket, requester, false), comment(ticket, agent, true));

        TicketDetailDto dto = mapper.toDetail(ticket, comments, List.of(), List.of(), false);

        assertThat(dto.comments()).hasSize(1);
        assertThat(dto.comments().get(0).internal()).isFalse();
    }

    @Test
    void toDetail_includesInternalCommentsWhenIncluded() {
        AppUser requester = user(1L, "customer@test.local", Role.CUSTOMER);
        AppUser agent = user(2L, "agent@test.local", Role.AGENT);
        Ticket ticket = ticket(requester);
        List<TicketComment> comments = List.of(comment(ticket, requester, false), comment(ticket, agent, true));

        TicketDetailDto dto = mapper.toDetail(ticket, comments, List.of(), List.of(), true);

        assertThat(dto.comments()).hasSize(2);
    }

    private ActivityLog activityLog(Ticket ticket, String action, String details) {
        ActivityLog log = new ActivityLog();
        log.setId((long) (action.hashCode() & 0xFFFF));
        log.setTicket(ticket);
        log.setActor(null);
        log.setAction(action);
        log.setDetails(details);
        log.setCreatedAt(Instant.EPOCH);
        return log;
    }

    @Test
    void toDetail_excludesSlaAndEscalationActivityWhenInternalCommentsNotIncluded() {
        AppUser requester = user(1L, "customer@test.local", Role.CUSTOMER);
        Ticket ticket = ticket(requester);
        List<ActivityLog> activity = List.of(
                activityLog(ticket, "CREATED", "Ticket created with priority LOW"),
                activityLog(ticket, "SLA_BREACHED", "First-response SLA breached"),
                activityLog(ticket, "ESCALATED", "notified team lead manager@supportdesk.test;"));

        TicketDetailDto dto = mapper.toDetail(ticket, List.of(), List.of(), activity, false);

        assertThat(dto.activity()).extracting("action").containsExactly("CREATED");
        assertThat(dto.activity()).noneMatch(a -> a.details() != null && a.details().contains("@"));
    }

    @Test
    void toDetail_includesFullActivityLogWhenInternalCommentsIncluded() {
        AppUser requester = user(1L, "customer@test.local", Role.CUSTOMER);
        Ticket ticket = ticket(requester);
        List<ActivityLog> activity = List.of(
                activityLog(ticket, "CREATED", "Ticket created with priority LOW"),
                activityLog(ticket, "SLA_BREACHED", "First-response SLA breached"),
                activityLog(ticket, "ESCALATED", "notified team lead manager@supportdesk.test;"));

        TicketDetailDto dto = mapper.toDetail(ticket, List.of(), List.of(), activity, true);

        assertThat(dto.activity()).extracting("action")
                .containsExactly("CREATED", "SLA_BREACHED", "ESCALATED");
    }

    @Test
    void toSummary_mapsNullAssigneeAndTeamToNull() {
        AppUser requester = user(1L, "customer@test.local", Role.CUSTOMER);
        Ticket ticket = ticket(requester);
        ticket.setAssignee(null);
        ticket.setTeam(null);

        var summary = mapper.toSummary(ticket);

        assertThat(summary.assignee()).isNull();
        assertThat(summary.team()).isNull();
        assertThat(summary.requester().email()).isEqualTo("customer@test.local");
    }

    @Test
    void toUserSummary_ofNullUserIsNull() {
        assertThat(mapper.toUserSummary(null)).isNull();
    }

    @Test
    void toTeamDto_ofNullTeamIsNull() {
        assertThat(mapper.toTeamDto(null)).isNull();
    }

    @Test
    void toCategoryDto_ofNullCategoryIsNull() {
        assertThat(mapper.toCategoryDto(null)).isNull();
    }

    @Test
    void toTeamDto_mapsFields() {
        Team team = new Team();
        team.setId(5L);
        team.setName("Platform");
        team.setDescription("desc");

        var dto = mapper.toTeamDto(team);

        assertThat(dto.id()).isEqualTo(5L);
        assertThat(dto.name()).isEqualTo("Platform");
        assertThat(dto.description()).isEqualTo("desc");
    }
}
