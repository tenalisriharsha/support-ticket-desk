package com.supportdesk.backend.web;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Category;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.repository.AppUserRepository;
import com.supportdesk.backend.repository.CategoryRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Full-stack exercise of ticket attachments: real security filter chain, real
 * {@code AttachmentService} and real H2-backed JPA repositories (including the actual
 * BLOB column added by {@code V3__attachment_content.sql}). Nothing here is mocked.
 *
 * <p>The documented 5&nbsp;MB upload cap is enforced by the servlet container parsing the
 * raw multipart request before it reaches Spring MVC; {@code MockMvc} builds parts
 * in-memory and never parses a real multipart byte stream, so it cannot observe that
 * enforcement (confirmed separately: a MockMvc upload of a 6&nbsp;MB file is accepted,
 * and the same request against the real embedded server aborts the connection instead of
 * returning a clean response). What the application layer controls -- the configured
 * limit and its mapping to a 400 -- is covered here instead: {@link
 * #multipartMaxFileSize_isConfiguredToFiveMegabytes()} checks the property feeding
 * Spring's {@code MultipartConfigElement}, and {@link
 * com.supportdesk.backend.exception.GlobalExceptionHandlerTest} checks the exception
 * mapping directly.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.seed.enabled=false",
    "spring.datasource.url=jdbc:h2:mem:attachment_api_it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class AttachmentApiIntegrationTest {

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

    @Value("${spring.servlet.multipart.max-file-size}")
    private String configuredMaxFileSize;

    private Category bugCategory;
    private AppUser customer;
    private AppUser otherCustomer;
    private AppUser agent;

    @BeforeEach
    void setUp() {
        bugCategory = categoryRepository.save(category("Bug", "Bug reports"));
        customer = appUserRepository.save(user("customer@test.local", "Cam Customer", Role.CUSTOMER));
        otherCustomer = appUserRepository.save(user("other@test.local", "Otto Other", Role.CUSTOMER));
        agent = appUserRepository.save(user("agent@test.local", "Agent One", Role.AGENT));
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

    private int createTicket(AppUser requester) throws Exception {
        Map<String, Object> body = Map.of(
                "title", "Something broke",
                "description", "It stopped working",
                "priority", "MEDIUM",
                "categoryId", bugCategory.getId());

        String response = mockMvc.perform(post("/api/tickets")
                        .with(httpBasic(requester.getEmail(), RAW_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asInt();
    }

    // --- upload ---

    @Test
    void upload_withoutAuth_returns401() throws Exception {
        int ticketId = createTicket(customer);
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/tickets/{id}/attachments", ticketId).file(file))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void upload_asOwningCustomer_returns201WithMetadata() throws Exception {
        int ticketId = createTicket(customer);
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/tickets/{id}/attachments", ticketId)
                        .file(file)
                        .with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filename", is("notes.txt")))
                .andExpect(jsonPath("$.contentType", is("text/plain")))
                .andExpect(jsonPath("$.sizeBytes", is(5)))
                .andExpect(jsonPath("$.uploadedBy.email", is(customer.getEmail())))
                .andExpect(jsonPath("$.createdAt", notNullValue()));
    }

    @Test
    void upload_asCustomerOnAnotherCustomersTicket_returns403() throws Exception {
        int ticketId = createTicket(customer);
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/tickets/{id}/attachments", ticketId)
                        .file(file)
                        .with(httpBasic(otherCustomer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void upload_asAgentOnAnyCustomersTicket_returns201() throws Exception {
        int ticketId = createTicket(customer);
        MockMultipartFile file = new MockMultipartFile("file", "log.txt", "text/plain", "agent note".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/tickets/{id}/attachments", ticketId)
                        .file(file)
                        .with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uploadedBy.email", is(agent.getEmail())));
    }

    @Test
    void upload_emptyFile_returns400() throws Exception {
        int ticketId = createTicket(customer);
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        mockMvc.perform(multipart("/api/tickets/{id}/attachments", ticketId)
                        .file(emptyFile)
                        .with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void upload_toUnknownTicket_returns404() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/tickets/{id}/attachments", 999999)
                        .file(file)
                        .with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isNotFound());
    }

    @Test
    void upload_recordsAnAttachmentAddedActivityEntryAndAppearsInTicketDetail() throws Exception {
        int ticketId = createTicket(customer);
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/tickets/{id}/attachments", ticketId)
                        .file(file)
                        .with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/tickets/{id}", ticketId).with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attachments", hasSize(1)))
                .andExpect(jsonPath("$.attachments[0].filename", is("notes.txt")))
                .andExpect(jsonPath("$.activity[?(@.action=='ATTACHMENT_ADDED')]", hasSize(1)))
                .andExpect(jsonPath("$.activity[?(@.action=='ATTACHMENT_ADDED')].details", contains("notes.txt")));
    }

    // --- download ---

    private int uploadAttachment(int ticketId, AppUser actor, String filename, byte[] content, String contentType) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", filename, contentType, content);
        String response = mockMvc.perform(multipart("/api/tickets/{id}/attachments", ticketId)
                        .file(file)
                        .with(httpBasic(actor.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asInt();
    }

    @Test
    void download_byOwningCustomer_returnsExactBytesWithContentTypeAndFilename() throws Exception {
        int ticketId = createTicket(customer);
        byte[] content = "the quick brown fox".getBytes(StandardCharsets.UTF_8);
        int attachmentId = uploadAttachment(ticketId, customer, "fox.txt", content, "text/plain");

        mockMvc.perform(get("/api/tickets/{ticketId}/attachments/{attachmentId}", ticketId, attachmentId)
                        .with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/plain"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"fox.txt\""))
                .andExpect(result -> org.junit.jupiter.api.Assertions.assertArrayEquals(
                        content, result.getResponse().getContentAsByteArray()));
    }

    @Test
    void download_withoutAuth_returns401() throws Exception {
        int ticketId = createTicket(customer);
        int attachmentId = uploadAttachment(ticketId, customer, "fox.txt", "data".getBytes(StandardCharsets.UTF_8), "text/plain");

        mockMvc.perform(get("/api/tickets/{ticketId}/attachments/{attachmentId}", ticketId, attachmentId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void download_byAnotherCustomer_returns403() throws Exception {
        int ticketId = createTicket(customer);
        int attachmentId = uploadAttachment(ticketId, customer, "fox.txt", "data".getBytes(StandardCharsets.UTF_8), "text/plain");

        mockMvc.perform(get("/api/tickets/{ticketId}/attachments/{attachmentId}", ticketId, attachmentId)
                        .with(httpBasic(otherCustomer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void download_asAgent_returns200EvenThoughNotTheRequester() throws Exception {
        int ticketId = createTicket(customer);
        int attachmentId = uploadAttachment(ticketId, customer, "fox.txt", "data".getBytes(StandardCharsets.UTF_8), "text/plain");

        mockMvc.perform(get("/api/tickets/{ticketId}/attachments/{attachmentId}", ticketId, attachmentId)
                        .with(httpBasic(agent.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void download_nonexistentAttachment_returns404() throws Exception {
        int ticketId = createTicket(customer);

        mockMvc.perform(get("/api/tickets/{ticketId}/attachments/{attachmentId}", ticketId, 999999)
                        .with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isNotFound());
    }

    @Test
    void download_attachmentBelongingToADifferentTicket_returns404() throws Exception {
        int ticketId = createTicket(customer);
        int otherTicketId = createTicket(customer);
        int attachmentId = uploadAttachment(ticketId, customer, "fox.txt", "data".getBytes(StandardCharsets.UTF_8), "text/plain");

        mockMvc.perform(get("/api/tickets/{ticketId}/attachments/{attachmentId}", otherTicketId, attachmentId)
                        .with(httpBasic(customer.getEmail(), RAW_PASSWORD)))
                .andExpect(status().isNotFound());
    }

    // --- configuration ---

    @Test
    void multipartMaxFileSize_isConfiguredToFiveMegabytes() {
        org.assertj.core.api.Assertions.assertThat(configuredMaxFileSize).isEqualTo("5MB");
    }
}
