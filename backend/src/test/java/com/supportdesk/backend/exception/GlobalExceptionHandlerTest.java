package com.supportdesk.backend.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * {@code MockMvc} cannot reproduce a real oversized multipart upload (it builds request
 * parts in-memory rather than parsing a raw multipart byte stream, so the servlet
 * container's {@code spring.servlet.multipart.max-file-size} enforcement never kicks in
 * -- see {@link com.supportdesk.backend.web.AttachmentApiIntegrationTest}). This unit
 * test instead confirms directly that if the servlet container ever throws {@link
 * MaxUploadSizeExceededException}, the handler maps it to the documented 400 response
 * rather than letting it surface as a 500.
 */
class GlobalExceptionHandlerTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-01-05T09:00:00Z"), ZoneOffset.UTC);
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(clock);

    @Test
    void handleMaxUploadSize_returns400WithAUserFacingMessage() {
        ResponseEntity<ApiError> response = handler.handleMaxUploadSize(new MaxUploadSizeExceededException(5_242_880));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().message()).isEqualTo("The uploaded file is too large.");
    }
}
