package com.supportdesk.backend.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Category;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.repository.AppUserRepository;
import com.supportdesk.backend.repository.CategoryRepository;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.ObjectMapper;

/**
 * Exercises the real embedded servlet container over a genuine HTTP socket ({@code
 * java.net.http.HttpClient}, not {@code MockMvc}'s in-memory request simulation),
 * covering two documented behaviors that nothing else in the suite verifies against the
 * real server:
 *
 * <ul>
 *   <li>the 5&nbsp;MB attachment upload cap (README/PROGRESS.md: "up to 5 MB") is
 *       enforced by the servlet container parsing the raw multipart byte stream --
 *       {@code MockMvc} builds parts in-memory and never parses that stream, so a
 *       MockMvc test of this limit would keep passing even if the real container
 *       silently accepted an oversized file (see the adjacent note in {@code
 *       AttachmentApiIntegrationTest} and {@code GlobalExceptionHandlerTest}, both of
 *       which explicitly defer this case to "the real embedded server");</li>
 *   <li>the CORS configuration in {@code SecurityConfig} (README: "CORS for the Angular
 *       dev server"), which otherwise has zero automated coverage.</li>
 * </ul>
 *
 * <p>The ticket-create-then-attach-then-download flow here also doubles as a golden-path
 * smoke test of the REST API surface the Angular app talks to, driven over real HTTP
 * exactly as a browser would, with nothing in the request/response path mocked.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
    "app.seed.enabled=false",
    "spring.datasource.url=jdbc:h2:mem:real_server_it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class RealServerFlowTest {

    private static final String RAW_PASSWORD = "Password123!";

    @LocalServerPort
    private int port;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private AppUser customer;
    private Category bugCategory;

    @BeforeEach
    void setUp() {
        // No @Transactional here: requests go through the real embedded server on its own
        // thread, so a test-method-scoped transaction would never see them. Each test gets
        // its own uniquely named fixtures instead, since nothing rolls back between methods.
        String unique = java.util.UUID.randomUUID().toString();
        bugCategory = categoryRepository.save(category("Bug-" + unique, "Bug reports"));
        customer = appUserRepository.save(user("customer-" + unique + "@test.local", "Cam Customer", Role.CUSTOMER));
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

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private String basicAuthHeader(String email) {
        String credentials = email + ":" + RAW_PASSWORD;
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    private int createTicketOverRealHttp() throws IOException, InterruptedException {
        Map<String, Object> body = Map.of(
                "title", "Something broke",
                "description", "It stopped working",
                "priority", "MEDIUM",
                "categoryId", bugCategory.getId());

        HttpRequest request = HttpRequest.newBuilder(uri("/api/tickets"))
                .header("Authorization", basicAuthHeader(customer.getEmail()))
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> response = httpClient.send(request, BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(201);
        return objectMapper.readTree(response.body()).get("id").asInt();
    }

    /** Builds a raw {@code multipart/form-data} body containing a single file part. */
    private byte[] multipartBody(String boundary, String filename, byte[] content) {
        String header = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: application/octet-stream\r\n\r\n";
        String footer = "\r\n--" + boundary + "--\r\n";

        byte[] headerBytes = header.getBytes(StandardCharsets.UTF_8);
        byte[] footerBytes = footer.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(headerBytes.length + content.length + footerBytes.length);
        buffer.put(headerBytes).put(content).put(footerBytes);
        return buffer.array();
    }

    private HttpResponse<byte[]> uploadOverRealHttp(int ticketId, String filename, byte[] content)
            throws IOException, InterruptedException {
        String boundary = "RealServerFlowTestBoundary";
        byte[] body = multipartBody(boundary, filename, content);

        HttpRequest request = HttpRequest.newBuilder(uri("/api/tickets/" + ticketId + "/attachments"))
                .header("Authorization", basicAuthHeader(customer.getEmail()))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(BodyPublishers.ofByteArray(body))
                .build();

        return httpClient.send(request, BodyHandlers.ofByteArray());
    }

    // --- real upload/download round trip, no mocks anywhere in the stack ---

    @Test
    void upload_thenDownload_overRealHttp_roundTripsExactBytes() throws Exception {
        int ticketId = createTicketOverRealHttp();
        byte[] content = "the quick brown fox jumps over the lazy dog".repeat(50).getBytes(StandardCharsets.UTF_8);

        HttpResponse<byte[]> uploadResponse = uploadOverRealHttp(ticketId, "fox.txt", content);
        assertThat(uploadResponse.statusCode()).isEqualTo(201);

        Map<?, ?> uploaded = objectMapper.readValue(uploadResponse.body(), Map.class);
        assertThat(uploaded.get("filename")).isEqualTo("fox.txt");
        int attachmentId = (Integer) uploaded.get("id");

        HttpRequest downloadRequest = HttpRequest.newBuilder(
                        uri("/api/tickets/" + ticketId + "/attachments/" + attachmentId))
                .header("Authorization", basicAuthHeader(customer.getEmail()))
                .GET()
                .build();
        HttpResponse<byte[]> downloadResponse = httpClient.send(downloadRequest, BodyHandlers.ofByteArray());

        assertThat(downloadResponse.statusCode()).isEqualTo(200);
        assertThat(downloadResponse.body()).isEqualTo(content);
    }

    @Test
    void upload_overTheConfiguredLimit_isRejectedByTheRealServer_notJustByMockMvc() throws Exception {
        int ticketId = createTicketOverRealHttp();
        byte[] oversized = new byte[6 * 1024 * 1024];

        boolean rejected;
        try {
            HttpResponse<byte[]> response = uploadOverRealHttp(ticketId, "big.bin", oversized);
            rejected = response.statusCode() != 201;
        } catch (IOException e) {
            // The servlet container is allowed to abort the connection before writing a
            // clean HTTP response once the raw multipart body exceeds the configured limit.
            rejected = true;
        }

        assertThat(rejected)
                .as("a 6MB upload must not succeed against the real server, even though the limit "
                        + "is invisible to MockMvc's in-memory multipart simulation")
                .isTrue();
    }

    @Test
    void upload_justUnderTheConfiguredLimit_stillSucceedsAgainstTheRealServer() throws Exception {
        int ticketId = createTicketOverRealHttp();
        byte[] justUnderLimit = new byte[4 * 1024 * 1024];

        HttpResponse<byte[]> response = uploadOverRealHttp(ticketId, "ok.bin", justUnderLimit);

        assertThat(response.statusCode()).isEqualTo(201);
    }

    // --- CORS, otherwise entirely untested ---

    @Test
    void preflightFromTheAngularDevServerOrigin_isAllowed() throws Exception {
        HttpResponse<String> response = sendPreflight("http://localhost:4200");

        assertThat(response.statusCode()).isBetween(200, 299);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).hasValue("http://localhost:4200");
    }

    @Test
    void preflightFromAnUnrecognizedOrigin_isNotGrantedAccess() throws Exception {
        HttpResponse<String> response = sendPreflight("http://evil.example");

        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }

    private HttpResponse<String> sendPreflight(String origin) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/tickets"))
                .header("Origin", origin)
                .header("Access-Control-Request-Method", "GET")
                .method("OPTIONS", BodyPublishers.noBody())
                .build();
        return httpClient.send(request, BodyHandlers.ofString());
    }
}
