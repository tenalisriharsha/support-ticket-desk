package com.supportdesk.backend.web;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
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
 * Full-stack exercise of the manager dashboard API: real security filter chain, real
 * {@code DashboardService} aggregation and real H2-backed JPA repositories. Nothing here
 * is mocked; precise compliance/average-time math against fixed instants is covered by
 * {@link com.supportdesk.backend.service.DashboardServiceTest}, so this focuses on
 * role gating and the dashboard reflecting tickets created through the real API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.seed.enabled=false",
    "spring.datasource.url=jdbc:h2:mem:dashboard_api_it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class DashboardApiIntegrationTest {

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

    private Category bugCategory;
    private AppUser customer;
    private AppUser agent;
    private AppUser manager;
    private AppUser admin;

    @BeforeEach
    void setUp() {
        bugCategory = categoryRepository.save(category("Bug", "Bug reports"));
        customer = appUserRepository.save(user("customer@test.local", "Cam Customer", Role.CUSTOMER));
        agent = appUserRepository.save(user("agent@test.local", "Agent One", Role.AGENT));
        manager = appUserRepository.save(user("manager@test.local", "Manager One", Role.MANAGER));
        admin = appUserRepository.save(user("admin@test.local", "Admin One", Role.ADMIN));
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

    private void createTicket(AppUser requester, String priority) throws Exception {
        Map<String, Object> body = Map.of(
                "title", "Something broke",
                "description", "It stopped working",
                "priority", priority,
                "categoryId", bugCategory.getId());

        mockMvc.perform(post("/api/tickets")
                        .with(httpBasic(requester.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated());
    }

    @Test
    void getDashboard_withoutAuth_returns401() throws Exception {
        mockMvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
    }

    @Test
    void getDashboard_asCustomer_returns403() throws Exception {
        mockMvc.perform(get("/api/dashboard").with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getDashboard_asAgent_returns403() throws Exception {
        mockMvc.perform(get("/api/dashboard").with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getDashboard_asAdmin_returns200() throws Exception {
        mockMvc.perform(get("/api/dashboard").with(httpBasic(admin.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void getDashboard_withNoTickets_reportsZeroCountsAndFullCompliance() throws Exception {
        mockMvc.perform(get("/api/dashboard").with(httpBasic(manager.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openTicketCount", is(0)))
                .andExpect(jsonPath("$.slaTrackedCount", is(0)))
                .andExpect(jsonPath("$.slaBreachedCount", is(0)))
                .andExpect(jsonPath("$.slaComplianceRate", is(100.0)))
                .andExpect(jsonPath("$.avgFirstResponseMinutes", nullValue()))
                .andExpect(jsonPath("$.avgResolutionMinutes", nullValue()));
    }

    @Test
    void getDashboard_reflectsTicketsCreatedThroughTheRealApi() throws Exception {
        createTicket(customer, "HIGH");
        createTicket(customer, "HIGH");
        createTicket(customer, "LOW");

        mockMvc.perform(get("/api/dashboard").with(httpBasic(manager.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openTicketCount", is(3)))
                .andExpect(jsonPath("$.ticketsByStatus[?(@.status=='NEW')].count", contains(3)))
                .andExpect(jsonPath("$.openTicketsByPriority[?(@.priority=='HIGH')].count", contains(2)))
                .andExpect(jsonPath("$.openTicketsByPriority[?(@.priority=='LOW')].count", contains(1)))
                .andExpect(jsonPath("$.slaTrackedCount", is(3)))
                .andExpect(jsonPath("$.slaBreachedCount", is(0)))
                .andExpect(jsonPath("$.slaComplianceRate", is(100.0)));
    }

    @Test
    void getDashboard_resolvingATicket_removesItFromOpenCountButKeepsItInStatusBreakdown() throws Exception {
        createTicket(customer, "MEDIUM");

        // Resolve the ticket via the real update endpoint so the dashboard sees a realistic transition.
        String listResponse = mockMvc.perform(get("/api/tickets").with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andReturn().getResponse().getContentAsString();
        int ticketId = objectMapper.readTree(listResponse).get("content").get(0).get("id").asInt();

        String detailResponse = mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andReturn().getResponse().getContentAsString();
        int version = objectMapper.readTree(detailResponse).get("version").asInt();

        Map<String, Object> update = Map.of(
                "title", "Something broke",
                "description", "It stopped working",
                "status", "RESOLVED",
                "priority", "MEDIUM",
                "categoryId", bugCategory.getId(),
                "version", version);
        mockMvc.perform(put("/api/tickets/{id}", ticketId)
                        .with(httpBasic(agent.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/dashboard").with(httpBasic(manager.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openTicketCount", is(0)))
                .andExpect(jsonPath("$.ticketsByStatus[?(@.status=='RESOLVED')].count", contains(1)))
                .andExpect(jsonPath("$.openTicketsByPriority[?(@.priority=='MEDIUM')].count", contains(0)))
                .andExpect(jsonPath("$.slaComplianceRate", is(100.0)));
    }
}
