package com.supportdesk.backend.web;

import com.supportdesk.backend.domain.TicketAttachment;
import com.supportdesk.backend.security.AppUserPrincipal;
import com.supportdesk.backend.service.AttachmentService;
import com.supportdesk.backend.web.dto.AttachmentDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/tickets/{ticketId}/attachments")
public class AttachmentController {

    private final AttachmentService attachmentService;

    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @PostMapping
    public ResponseEntity<AttachmentDto> upload(
            @PathVariable Long ticketId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        AttachmentDto created = attachmentService.upload(ticketId, file, principal.getAppUser());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{attachmentId}")
    public ResponseEntity<byte[]> download(
            @PathVariable Long ticketId,
            @PathVariable Long attachmentId,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        TicketAttachment attachment = attachmentService.download(ticketId, attachmentId, principal.getAppUser());
        String safeFilename = attachment.getFilename().replaceAll("[\"\\r\\n]", "_");
        MediaType contentType;
        try {
            contentType = MediaType.parseMediaType(attachment.getContentType());
        } catch (org.springframework.http.InvalidMediaTypeException e) {
            contentType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + safeFilename + "\"")
                .body(attachment.getContent());
    }
}
