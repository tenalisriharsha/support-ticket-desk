package com.supportdesk.backend.web;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.isIn;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Category;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.repository.AppUserRepository;
import com.supportdesk.backend.repository.CategoryRepository;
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
 * Full-stack exercise of the SLA engine (business-hours countdowns, pause/resume,
 * escalation rules) through the real REST API, real security filter chain and real
 * H2-backed JPA repositories. Nothing here is mocked. {@code sla_policy} and
 * {@code escalation_rule} are seeded once per priority by the V2 Flyway migration
 * (independent of {@code app.seed.enabled}), so every test starts from those four
 * rows per table.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.seed.enabled=false",
    "spring.datasource.url=jdbc:h2:mem:sla_api_it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class SlaApiIntegrationTest {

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
    private CategoryRepository categoryRepository;

    @Autowired
    private EntityManager entityManager;

    private Category bugCategory;
    private AppUser customer;
    private AppUser agent;
    private AppUser manager;

    @BeforeEach
    void setUp() {
        bugCategory = categoryRepository.save(category("Bug", "Bug reports"));
        customer = appUserRepository.save(user("customer@test.local", "Cam Customer", Role.CUSTOMER));
        agent = appUserRepository.save(user("agent@test.local", "Agent One", Role.AGENT));
        manager = appUserRepository.save(user("manager@test.local", "Manager One", Role.MANAGER));
    }

    private Category category(String name, String description) {
        Category c = new Category();
        c.setName(name);
        c.setDescription(description);
        return c;
    }

    private AppUser user(String email, String fullName, Role role) {
        AppUser u = new AppUser();
        u.setEmail(email);
        u.setFullName(fullName);
        u.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        u.setRole(role);
        u.setCreatedAt(clock.instant());
        return u;
    }

    private int createTicket(AppUser requester, String priority) throws Exception {
        Map<String, Object> body = Map.of(
                "title", "Something broke",
                "description", "It stopped working",
                "priority", priority,
                "categoryId", bugCategory.getId());

        String response = mockMvc.perform(post("/api/tickets")
                        .with(httpBasic(requester.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asInt();
    }

    private void updateTicketStatus(int ticketId, String status, int version, AppUser actor) throws Exception {
        Map<String, Object> body = Map.of(
                "title", "Something broke",
                "description", "It stopped working",
                "status", status,
                "priority", "MEDIUM",
                "categoryId", bugCategory.getId(),
                "version", version);

        mockMvc.perform(put("/api/tickets/{id}", ticketId)
                        .with(httpBasic(actor.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());
    }

    // --- GET /api/sla-policies ---

    @Test
    void policies_withoutAuth_returns401() throws Exception {
        mockMvc.perform(get("/api/sla-policies")).andExpect(status().isUnauthorized());
    }

    @Test
    void policies_asCustomer_returns403() throws Exception {
        mockMvc.perform(get("/api/sla-policies").with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void policies_asAgent_returnsTheFourSeededPoliciesSortedByPriority() throws Exception {
        mockMvc.perform(get("/api/sla-policies").with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].priority", is("LOW")))
                .andExpect(jsonPath("$[0].firstResponseMinutes", is(240)))
                .andExpect(jsonPath("$[1].priority", is("MEDIUM")))
                .andExpect(jsonPath("$[2].priority", is("HIGH")))
                .andExpect(jsonPath("$[3].priority", is("URGENT")))
                .andExpect(jsonPath("$[3].firstResponseMinutes", is(15)))
                .andExpect(jsonPath("$[3].resolutionMinutes", is(240)));
    }

    // --- PUT /api/sla-policies/{priority} ---

    @Test
    void updatePolicy_asAgent_returns403() throws Exception {
        Map<String, Object> body = Map.of(
                "firstResponseMinutes", 10, "resolutionMinutes", 100, "warningThresholdPercent", 80, "version", 0);

        mockMvc.perform(put("/api/sla-policies/{priority}", "URGENT")
                        .with(httpBasic(agent.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden());
    }

    @Test
    void updatePolicy_asManager_updatesFieldsAndBumpsVersion() throws Exception {
        Map<String, Object> body = Map.of(
                "firstResponseMinutes", 10, "resolutionMinutes", 100, "warningThresholdPercent", 70, "version", 0);

        mockMvc.perform(put("/api/sla-policies/{priority}", "URGENT")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstResponseMinutes", is(10)))
                .andExpect(jsonPath("$.resolutionMinutes", is(100)))
                .andExpect(jsonPath("$.warningThresholdPercent", is(70)))
                .andExpect(jsonPath("$.version", is(1)));
    }

    @Test
    void updatePolicy_staleVersion_returns409() throws Exception {
        Map<String, Object> body = Map.of(
                "firstResponseMinutes", 10, "resolutionMinutes", 100, "warningThresholdPercent", 70, "version", 0);
        mockMvc.perform(put("/api/sla-policies/{priority}", "URGENT")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());
        entityManager.flush();

        mockMvc.perform(put("/api/sla-policies/{priority}", "URGENT")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isConflict());
    }

    @Test
    void updatePolicy_warningThresholdAbove100_returns400() throws Exception {
        Map<String, Object> body = Map.of(
                "firstResponseMinutes", 10, "resolutionMinutes", 100, "warningThresholdPercent", 150, "version", 0);

        mockMvc.perform(put("/api/sla-policies/{priority}", "URGENT")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.warningThresholdPercent", notNullValue()));
    }

    @Test
    void updatePolicy_firstResponseMinutesBelowMinimum_returns400() throws Exception {
        Map<String, Object> body = Map.of(
                "firstResponseMinutes", 0, "resolutionMinutes", 100, "warningThresholdPercent", 80, "version", 0);

        mockMvc.perform(put("/api/sla-policies/{priority}", "URGENT")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.firstResponseMinutes", notNullValue()));
    }

    @Test
    void updatePolicy_firstResponseMinutesExcessivelyLarge_returns400() throws Exception {
        Map<String, Object> body = Map.of(
                "firstResponseMinutes", 2_000_000_000, "resolutionMinutes", 100, "warningThresholdPercent", 80,
                "version", 0);

        mockMvc.perform(put("/api/sla-policies/{priority}", "LOW")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.firstResponseMinutes", notNullValue()));
    }

    @Test
    void updatePolicy_resolutionMinutesExcessivelyLarge_returns400() throws Exception {
        Map<String, Object> body = Map.of(
                "firstResponseMinutes", 240, "resolutionMinutes", 2_000_000_000, "warningThresholdPercent", 80,
                "version", 0);

        mockMvc.perform(put("/api/sla-policies/{priority}", "LOW")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.resolutionMinutes", notNullValue()));
    }

    // --- GET /api/escalation-rules ---

    @Test
    void escalationRules_withoutAuth_returns401() throws Exception {
        mockMvc.perform(get("/api/escalation-rules")).andExpect(status().isUnauthorized());
    }

    @Test
    void escalationRules_asAgent_returnsTheFourSeededRulesSortedByPriority() throws Exception {
        mockMvc.perform(get("/api/escalation-rules").with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].priority", is("LOW")))
                .andExpect(jsonPath("$[0].notifyTeamLeadOnBreach", is(false)))
                .andExpect(jsonPath("$[2].priority", is("HIGH")))
                .andExpect(jsonPath("$[2].raisePriorityOnBreach", is(true)))
                .andExpect(jsonPath("$[3].priority", is("URGENT")))
                .andExpect(jsonPath("$[3].reassignToTeamLeadOnBreach", is(true)));
    }

    // --- PUT /api/escalation-rules/{priority} ---

    @Test
    void updateEscalationRule_asAgent_returns403() throws Exception {
        Map<String, Object> body = Map.of(
                "enabled", false, "raisePriorityOnBreach", true,
                "reassignToTeamLeadOnBreach", true, "notifyTeamLeadOnBreach", true, "version", 0);

        mockMvc.perform(put("/api/escalation-rules/{priority}", "LOW")
                        .with(httpBasic(agent.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateEscalationRule_asManager_updatesFieldsAndBumpsVersion() throws Exception {
        Map<String, Object> body = Map.of(
                "enabled", false, "raisePriorityOnBreach", true,
                "reassignToTeamLeadOnBreach", true, "notifyTeamLeadOnBreach", true, "version", 0);

        mockMvc.perform(put("/api/escalation-rules/{priority}", "LOW")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled", is(false)))
                .andExpect(jsonPath("$.raisePriorityOnBreach", is(true)))
                .andExpect(jsonPath("$.version", is(1)));
    }

    @Test
    void updateEscalationRule_staleVersion_returns409() throws Exception {
        Map<String, Object> body = Map.of(
                "enabled", false, "raisePriorityOnBreach", true,
                "reassignToTeamLeadOnBreach", true, "notifyTeamLeadOnBreach", true, "version", 0);
        mockMvc.perform(put("/api/escalation-rules/{priority}", "LOW")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());
        entityManager.flush();

        mockMvc.perform(put("/api/escalation-rules/{priority}", "LOW")
                        .with(httpBasic(manager.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isConflict());
    }

    // --- SLA wiring on the ticket lifecycle (create, comment, status changes) ---

    @Test
    void createTicket_includesAFreshSlaSummaryThatIsNotYetBreachedPausedOrMet() throws Exception {
        int ticketId = createTicket(customer, "HIGH");

        mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sla", notNullValue()))
                .andExpect(jsonPath("$.sla.firstResponseDueAt", notNullValue()))
                .andExpect(jsonPath("$.sla.resolutionDueAt", notNullValue()))
                .andExpect(jsonPath("$.sla.firstRespondedAt", nullValue()))
                .andExpect(jsonPath("$.sla.paused", is(false)))
                .andExpect(jsonPath("$.sla.escalated", is(false)))
                .andExpect(jsonPath("$.sla.firstResponseStatus", isIn(java.util.List.of("ON_TRACK", "WARNING"))));
    }

    @Test
    void listTickets_includesSlaSummaryForEachTicket() throws Exception {
        createTicket(customer, "LOW");

        mockMvc.perform(get("/api/tickets").with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sla", notNullValue()));
    }

    @Test
    void agentComment_recordsFirstResponseAndTicketSlaBecomesMet() throws Exception {
        int ticketId = createTicket(customer, "MEDIUM");

        Map<String, Object> comment = Map.of("body", "Looking into this now", "internal", false);
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .with(httpBasic(agent.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(comment)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sla.firstRespondedAt", notNullValue()))
                .andExpect(jsonPath("$.sla.firstResponseStatus", is("MET")));
    }

    @Test
    void customerComment_doesNotRecordFirstResponse() throws Exception {
        int ticketId = createTicket(customer, "MEDIUM");

        Map<String, Object> comment = Map.of("body", "Any update?", "internal", false);
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .with(httpBasic(customer.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(comment)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sla.firstRespondedAt", nullValue()))
                .andExpect(jsonPath("$.sla.firstResponseStatus", isIn(java.util.List.of("ON_TRACK", "WARNING"))));
    }

    @Test
    void movingTicketToPendingCustomer_pausesTheSlaAndLeavingItResumes() throws Exception {
        int ticketId = createTicket(customer, "MEDIUM");

        updateTicketStatus(ticketId, "PENDING_CUSTOMER", 0, agent);
        mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sla.paused", is(true)))
                .andExpect(jsonPath("$.sla.firstResponseStatus", is("PAUSED")));

        updateTicketStatus(ticketId, "OPEN", 1, agent);
        mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sla.paused", is(false)));
    }

    @Test
    void resolvingATicket_marksResolutionMet() throws Exception {
        int ticketId = createTicket(customer, "MEDIUM");

        updateTicketStatus(ticketId, "RESOLVED", 0, agent);

        mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sla.resolvedAt", notNullValue()))
                .andExpect(jsonPath("$.sla.resolutionStatus", is("MET")));
    }

    @Test
    void reopeningAResolvedTicket_clearsResolvedAt() throws Exception {
        int ticketId = createTicket(customer, "MEDIUM");
        updateTicketStatus(ticketId, "RESOLVED", 0, agent);

        updateTicketStatus(ticketId, "OPEN", 1, agent);

        mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sla.resolvedAt", nullValue()))
                .andExpect(jsonPath("$.sla.resolutionStatus", isIn(java.util.List.of("ON_TRACK", "WARNING"))));
    }
}
