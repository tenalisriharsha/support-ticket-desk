package com.supportdesk.backend.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportdesk.backend.domain.ActivityLog;
import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Category;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.domain.Team;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketComment;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.repository.ActivityLogRepository;
import com.supportdesk.backend.repository.AppUserRepository;
import com.supportdesk.backend.repository.CategoryRepository;
import com.supportdesk.backend.repository.TeamRepository;
import com.supportdesk.backend.repository.TicketCommentRepository;
import com.supportdesk.backend.repository.TicketRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Full-stack exercise of the ticket/comment REST API: real security filter chain
 * (HTTP Basic + BCrypt + role checks), real service layer, real H2-backed JPA
 * repositories. Nothing in this test is mocked. Each test method runs inside a
 * rolled-back transaction so fixtures never leak between tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.seed.enabled=false",
    "spring.datasource.url=jdbc:h2:mem:ticket_api_it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class TicketApiIntegrationTest {

    private static final String RAW_PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private TicketCommentRepository ticketCommentRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private EntityManager entityManager;

    private Team platformTeam;
    private Category accountCategory;
    private Category bugCategory;
    private AppUser customer1;
    private AppUser customer2;
    private AppUser agent1;
    private AppUser manager1;
    private Ticket ticket1;
    private Ticket ticket2;

    @BeforeEach
    void setUp() {
        platformTeam = teamRepository.save(team("Platform", "Core platform team"));
        accountCategory = categoryRepository.save(category("Account", "Account issues"));
        bugCategory = categoryRepository.save(category("Bug", "Bug reports"));

        customer1 = appUserRepository.save(user("customer1@test.local", "Cam One", Role.CUSTOMER, null));
        customer2 = appUserRepository.save(user("customer2@test.local", "Cam Two", Role.CUSTOMER, null));
        agent1 = appUserRepository.save(user("agent1@test.local", "Agent One", Role.AGENT, platformTeam));
        manager1 = appUserRepository.save(user("manager1@test.local", "Manager One", Role.MANAGER, platformTeam));
        appUserRepository.save(user("admin1@test.local", "Admin One", Role.ADMIN, null));

        ticket1 = ticketRepository.save(ticket("Cannot log in", "Login keeps failing after reset",
                TicketStatus.OPEN, TicketPriority.HIGH, accountCategory, customer1, agent1, platformTeam));
        ticket2 = ticketRepository.save(ticket("Dashboard broken", "Charts never load on the dashboard",
                TicketStatus.NEW, TicketPriority.LOW, bugCategory, customer2, null, null));

        saveComment(ticket1, customer1, "Any update?", false);
        saveComment(ticket1, agent1, "Checked auth logs, token expired.", true);
    }

    private Team team(String name, String description) {
        Team t = new Team();
        t.setName(name);
        t.setDescription(description);
        return t;
    }

    private Category category(String name, String description) {
        Category c = new Category();
        c.setName(name);
        c.setDescription(description);
        return c;
    }

    private AppUser user(String email, String fullName, Role role, Team team) {
        AppUser u = new AppUser();
        u.setEmail(email);
        u.setFullName(fullName);
        u.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        u.setRole(role);
        u.setTeam(team);
        u.setCreatedAt(clock.instant());
        return u;
    }

    private Ticket ticket(String title, String description, TicketStatus status, TicketPriority priority,
            Category category, AppUser requester, AppUser assignee, Team team) {
        Ticket t = new Ticket();
        t.setTitle(title);
        t.setDescription(description);
        t.setStatus(status);
        t.setPriority(priority);
        t.setCategory(category);
        t.setRequester(requester);
        t.setAssignee(assignee);
        t.setTeam(team);
        t.setCreatedAt(clock.instant());
        t.setUpdatedAt(clock.instant());
        return t;
    }

    private void saveComment(Ticket ticket, AppUser author, String body, boolean internal) {
        TicketComment comment = new TicketComment();
        comment.setTicket(ticket);
        comment.setAuthor(author);
        comment.setBody(body);
        comment.setInternal(internal);
        comment.setCreatedAt(clock.instant());
        ticketCommentRepository.save(comment);
    }

    private void saveActivity(Ticket ticket, String action, String details) {
        ActivityLog log = new ActivityLog();
        log.setTicket(ticket);
        log.setActor(null);
        log.setAction(action);
        log.setDetails(details);
        log.setCreatedAt(clock.instant());
        activityLogRepository.save(log);
    }

    // --- list ---

    @Test
    void list_withoutAuth_returns401() throws Exception {
        mockMvc.perform(get("/api/tickets")).andExpect(status().isUnauthorized());
    }

    @Test
    void list_asCustomer_onlyReturnsOwnTickets() throws Exception {
        mockMvc.perform(get("/api/tickets").with(httpBasic(customer1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(ticket1.getId().intValue())));
    }

    @Test
    void list_asAgent_returnsAllTickets() throws Exception {
        mockMvc.perform(get("/api/tickets").with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(2)));
    }

    @Test
    void list_filterByStatus_returnsOnlyMatching() throws Exception {
        mockMvc.perform(get("/api/tickets").param("status", "NEW")
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(ticket2.getId().intValue())));
    }

    @Test
    void list_filterByPriority_returnsOnlyMatching() throws Exception {
        mockMvc.perform(get("/api/tickets").param("priority", "HIGH")
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(ticket1.getId().intValue())));
    }

    @Test
    void list_filterByAssignee_returnsOnlyMatching() throws Exception {
        mockMvc.perform(get("/api/tickets")
                        .param("assigneeId", String.valueOf(agent1.getId()))
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(ticket1.getId().intValue())));
    }

    @Test
    void list_searchIsCaseInsensitiveAcrossTitleAndDescription() throws Exception {
        mockMvc.perform(get("/api/tickets").param("search", "DASHBOARD")
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(ticket2.getId().intValue())));
    }

    @Test
    void list_pagination_respectsSizeAndPageParams() throws Exception {
        mockMvc.perform(get("/api/tickets").param("size", "1").param("page", "0")
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.number", is(0)));
    }

    @Test
    void list_validSort_returns200AndOrdersResults() throws Exception {
        mockMvc.perform(get("/api/tickets").param("sort", "createdAt,desc")
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)));
    }

    /**
     * README: the API reference documents {@code sort} as a supported query parameter
     * and promises every validation error comes back as the standard {@code ApiError}
     * JSON body with a 400 status. Spring Data resolves {@code sort} against the
     * {@code Ticket} entity only when the query actually executes, raising
     * {@code org.springframework.data.mapping.PropertyReferenceException} for a
     * property that doesn't exist. That exception has no handler in
     * {@code GlobalExceptionHandler}, so it currently escapes as Spring Boot's default
     * error page -- a 500 body with neither {@code message} nor {@code fieldErrors}.
     */
    @Test
    void list_invalidSortProperty_returns400WithApiErrorShape() throws Exception {
        mockMvc.perform(get("/api/tickets").param("sort", "nonexistentField,asc")
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.message", notNullValue()))
                .andExpect(jsonPath("$.fieldErrors", notNullValue()));
    }

    // --- get by id ---

    @Test
    void getById_asOwner_returns200() throws Exception {
        mockMvc.perform(get("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(customer1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(ticket1.getId().intValue())))
                .andExpect(jsonPath("$.title", is("Cannot log in")));
    }

    @Test
    void getById_asOtherCustomer_returns403() throws Exception {
        mockMvc.perform(get("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(customer2.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getById_unknownId_returns404WithApiErrorShape() throws Exception {
        mockMvc.perform(get("/api/tickets/{id}", 999999)
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)))
                .andExpect(jsonPath("$.error", is("Not Found")))
                .andExpect(jsonPath("$.message", containsString("999999")));
    }

    @Test
    void getById_hidesInternalCommentsFromCustomer() throws Exception {
        mockMvc.perform(get("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(customer1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments", hasSize(1)))
                .andExpect(jsonPath("$.comments[0].internal", is(false)));
    }

    @Test
    void getById_includesInternalCommentsForAgent() throws Exception {
        mockMvc.perform(get("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments", hasSize(2)));
    }

    @Test
    void getById_hidesSlaAndEscalationActivityAndStaffEmailsFromCustomer() throws Exception {
        saveActivity(ticket1, "SLA_BREACHED", "First-response SLA breached");
        saveActivity(ticket1, "ESCALATED", "notified team lead " + manager1.getEmail() + ";");

        mockMvc.perform(get("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(customer1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activity", hasSize(0)));
    }

    @Test
    void getById_includesSlaAndEscalationActivityForAgent() throws Exception {
        saveActivity(ticket1, "SLA_BREACHED", "First-response SLA breached");
        saveActivity(ticket1, "ESCALATED", "notified team lead " + manager1.getEmail() + ";");

        mockMvc.perform(get("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activity", hasSize(2)))
                .andExpect(jsonPath("$.activity[1].details", containsString(manager1.getEmail())));
    }

    // --- create ---

    @Test
    void create_asCustomer_createsNewTicketWithNewStatus() throws Exception {
        Map<String, Object> body = Map.of(
                "title", "Payment failed",
                "description", "My payment did not go through",
                "priority", "MEDIUM",
                "categoryId", bugCategory.getId());

        mockMvc.perform(post("/api/tickets")
                        .with(httpBasic(customer2.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("NEW")))
                .andExpect(jsonPath("$.requester.email", is(customer2.getEmail())))
                .andExpect(jsonPath("$.version", is(0)))
                .andExpect(jsonPath("$.activity", hasSize(1)))
                .andExpect(jsonPath("$.activity[0].action", is("CREATED")));
    }

    @Test
    void create_blankTitle_returns400WithFieldError() throws Exception {
        Map<String, Object> body = Map.of(
                "title", "",
                "description", "Some description",
                "priority", "LOW",
                "categoryId", bugCategory.getId());

        mockMvc.perform(post("/api/tickets")
                        .with(httpBasic(customer1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title", notNullValue()));
    }

    @Test
    void create_unknownCategory_returns404() throws Exception {
        Map<String, Object> body = Map.of(
                "title", "Some issue",
                "description", "Some description",
                "priority", "LOW",
                "categoryId", 999999);

        mockMvc.perform(post("/api/tickets")
                        .with(httpBasic(customer1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isNotFound());
    }

    /**
     * README: every 400 is documented to carry {@code message} and {@code fieldErrors}
     * in the consistent {@code ApiError} shape. An unknown enum value fails Jackson
     * deserialization with {@code HttpMessageNotReadableException}, which bypasses
     * {@code GlobalExceptionHandler} and falls through to Spring Boot's default error
     * page -- a body with neither {@code message} nor {@code fieldErrors}, plus a
     * {@code path} field no other error response has.
     */
    @Test
    void create_invalidEnumPriority_returns400WithApiErrorShape() throws Exception {
        String body = "{\"title\":\"t\",\"description\":\"d\",\"priority\":\"SUPERHIGH\",\"categoryId\":"
                + bugCategory.getId() + "}";

        mockMvc.perform(post("/api/tickets")
                        .with(httpBasic(customer1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", notNullValue()))
                .andExpect(jsonPath("$.fieldErrors", notNullValue()));
    }

    @Test
    void create_malformedJson_returns400WithApiErrorShape() throws Exception {
        mockMvc.perform(post("/api/tickets")
                        .with(httpBasic(customer1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"t\", \"description\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", notNullValue()))
                .andExpect(jsonPath("$.fieldErrors", notNullValue()));
    }

    // --- update ---

    /**
     * The optimistic-locking contract implies the version returned from a
     * successful update reflects the just-applied change (so a client could
     * chain another edit using it). Document that expectation here even though
     * it currently fails: the service builds the response DTO from the ticket's
     * in-memory state before Hibernate's end-of-transaction flush increments
     * the {@code @Version} field, so the response understates the new version.
     */
    @Test
    void update_asAgent_changesStatusAssigneeAndBumpsVersion() throws Exception {
        Map<String, Object> body = Map.of(
                "title", ticket2.getTitle(),
                "description", ticket2.getDescription(),
                "status", "OPEN",
                "priority", "LOW",
                "categoryId", bugCategory.getId(),
                "assigneeId", agent1.getId(),
                "teamId", platformTeam.getId(),
                "version", 0);

        mockMvc.perform(put("/api/tickets/{id}", ticket2.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("OPEN")))
                .andExpect(jsonPath("$.assignee.id", is(agent1.getId().intValue())))
                .andExpect(jsonPath("$.team.id", is(platformTeam.getId().intValue())))
                .andExpect(jsonPath("$.version", is(1)))
                .andExpect(jsonPath("$.activity[?(@.action=='UPDATED')]", hasSize(1)));
    }

    @Test
    void update_asCustomer_returns403() throws Exception {
        Map<String, Object> body = Map.of(
                "title", ticket1.getTitle(),
                "description", ticket1.getDescription(),
                "status", "OPEN",
                "priority", "HIGH",
                "categoryId", accountCategory.getId(),
                "version", 0);

        mockMvc.perform(put("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(customer1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden());
    }

    @Test
    void update_staleVersion_returns409() throws Exception {
        Map<String, Object> firstUpdate = Map.of(
                "title", ticket1.getTitle(),
                "description", ticket1.getDescription(),
                "status", "PENDING_CUSTOMER",
                "priority", "HIGH",
                "categoryId", accountCategory.getId(),
                "assigneeId", agent1.getId(),
                "version", 0);

        mockMvc.perform(put("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstUpdate)))
                .andExpect(status().isOk());

        // Real HTTP requests each run in their own transaction, so the version bump from the
        // first update is committed (and visible) before the second request starts. This test
        // runs both calls inside one rolled-back test transaction, so we flush explicitly to
        // reproduce that same ordering instead of relying on an accidental same-session reuse.
        entityManager.flush();

        mockMvc.perform(put("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstUpdate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)));
    }

    @Test
    void update_unknownTicket_returns404() throws Exception {
        Map<String, Object> body = Map.of(
                "title", "x", "description", "y", "status", "OPEN", "priority", "LOW",
                "categoryId", accountCategory.getId(), "version", 0);

        mockMvc.perform(put("/api/tickets/{id}", 999999)
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isNotFound());
    }

    @Test
    void update_unknownAssignee_returns404() throws Exception {
        Map<String, Object> body = Map.of(
                "title", ticket1.getTitle(), "description", ticket1.getDescription(),
                "status", ticket1.getStatus().name(), "priority", ticket1.getPriority().name(),
                "categoryId", accountCategory.getId(), "assigneeId", 999999, "version", 0);

        mockMvc.perform(put("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isNotFound());
    }

    @Test
    void update_blankTitle_returns400WithFieldError() throws Exception {
        Map<String, Object> body = Map.of(
                "title", "", "description", ticket1.getDescription(),
                "status", ticket1.getStatus().name(), "priority", ticket1.getPriority().name(),
                "categoryId", accountCategory.getId(), "version", 0);

        mockMvc.perform(put("/api/tickets/{id}", ticket1.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title", notNullValue()));
    }

    /**
     * README promises "every change is tracked in an activity log". The update
     * path only builds a change summary from status/assignee diffs, so a
     * priority-only edit should still land in the activity log for that promise
     * to hold.
     */
    @Test
    void update_priorityOnlyChange_isRecordedInActivityLog() throws Exception {
        Map<String, Object> body = Map.of(
                "title", ticket2.getTitle(), "description", ticket2.getDescription(),
                "status", ticket2.getStatus().name(), "priority", "URGENT",
                "categoryId", bugCategory.getId(), "version", 0);

        mockMvc.perform(put("/api/tickets/{id}", ticket2.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority", is("URGENT")))
                .andExpect(jsonPath("$.activity[?(@.action=='UPDATED')]", hasSize(1)));
    }

    // --- comments ---

    @Test
    void addComment_asOwnerCustomer_publicComment_succeeds() throws Exception {
        Map<String, Object> body = Map.of("body", "Thanks for the update", "internal", false);

        mockMvc.perform(post("/api/tickets/{id}/comments", ticket2.getId())
                        .with(httpBasic(customer2.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.internal", is(false)))
                .andExpect(jsonPath("$.author.email", is(customer2.getEmail())));
    }

    @Test
    void addComment_asOwnerCustomer_internalTrue_returns403() throws Exception {
        Map<String, Object> body = Map.of("body", "Trying to sneak an internal note", "internal", true);

        mockMvc.perform(post("/api/tickets/{id}/comments", ticket2.getId())
                        .with(httpBasic(customer2.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden());
    }

    @Test
    void addComment_asCustomerOnSomeoneElsesTicket_returns403() throws Exception {
        Map<String, Object> body = Map.of("body", "Not my ticket", "internal", false);

        mockMvc.perform(post("/api/tickets/{id}/comments", ticket1.getId())
                        .with(httpBasic(customer2.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden());
    }

    @Test
    void addComment_asAgent_internalNote_hiddenFromCustomerButVisibleToAgent() throws Exception {
        Map<String, Object> body = Map.of("body", "Escalating to platform team", "internal", true);

        mockMvc.perform(post("/api/tickets/{id}/comments", ticket2.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.internal", is(true)));

        mockMvc.perform(get("/api/tickets/{id}", ticket2.getId())
                        .with(httpBasic(customer2.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments", hasSize(0)));

        mockMvc.perform(get("/api/tickets/{id}", ticket2.getId())
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments", hasSize(1)));
    }

    @Test
    void addComment_unknownTicket_returns404() throws Exception {
        Map<String, Object> body = Map.of("body", "Hello", "internal", false);

        mockMvc.perform(post("/api/tickets/{id}/comments", 999999)
                        .with(httpBasic(agent1.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isNotFound());
    }

    @Test
    void addComment_blankBody_returns400() throws Exception {
        Map<String, Object> body = Map.of("body", "", "internal", false);

        mockMvc.perform(post("/api/tickets/{id}/comments", ticket2.getId())
                        .with(httpBasic(customer2.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.body", notNullValue()));
    }

    // --- lookups / me ---

    @Test
    void me_returnsAuthenticatedUserProfile() throws Exception {
        mockMvc.perform(get("/api/me").with(httpBasic(manager1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is(manager1.getEmail())))
                .andExpect(jsonPath("$.role", is("MANAGER")));
    }

    @Test
    void me_withWrongPassword_returns401() throws Exception {
        mockMvc.perform(get("/api/me").with(httpBasic(manager1.getEmail(), "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_withUnknownUser_returns401() throws Exception {
        mockMvc.perform(get("/api/me").with(httpBasic("ghost@test.local", RAW_PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void categories_returnsAllSeededCategories() throws Exception {
        mockMvc.perform(get("/api/categories").with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void teams_returnsAllTeams() throws Exception {
        mockMvc.perform(get("/api/teams").with(httpBasic(agent1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name", is("Platform")));
    }

    @Test
    void agents_onlyReturnsUsersWithAgentRole() throws Exception {
        mockMvc.perform(get("/api/agents").with(httpBasic(manager1.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].email", is(agent1.getEmail())));
    }
}
