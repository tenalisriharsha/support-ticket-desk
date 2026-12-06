package com.supportdesk.backend.service;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketAttachment;
import com.supportdesk.backend.exception.ResourceNotFoundException;
import com.supportdesk.backend.repository.TicketAttachmentRepository;
import com.supportdesk.backend.repository.TicketRepository;
import com.supportdesk.backend.web.TicketMapper;
import com.supportdesk.backend.web.dto.AttachmentDto;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
public class AttachmentService {

    private final TicketRepository ticketRepository;
    private final TicketAttachmentRepository attachmentRepository;
    private final ActivityLogService activityLogService;
    private final TicketMapper mapper;
    private final Clock clock;

    public AttachmentService(
            TicketRepository ticketRepository,
            TicketAttachmentRepository attachmentRepository,
            ActivityLogService activityLogService,
            TicketMapper mapper,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.attachmentRepository = attachmentRepository;
        this.activityLogService = activityLogService;
        this.mapper = mapper;
        this.clock = clock;
    }

    public AttachmentDto upload(Long ticketId, MultipartFile file, AppUser actor) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file was provided");
        }

        Ticket ticket = findTicketOrThrow(ticketId);
        assertCanAccess(ticket, actor);

        TicketAttachment attachment = new TicketAttachment();
        attachment.setTicket(ticket);
        attachment.setFilename(originalFilenameOf(file));
        attachment.setContentType(file.getContentType() != null ? file.getContentType() : "application/octet-stream");
        attachment.setSizeBytes(file.getSize());
        attachment.setUploadedBy(actor);
        attachment.setCreatedAt(clock.instant());
        attachment.setContent(readBytes(file));

        attachment = attachmentRepository.save(attachment);
        activityLogService.record(ticket, actor, "ATTACHMENT_ADDED", attachment.getFilename());

        return mapper.toAttachmentDto(attachment);
    }

    @Transactional(readOnly = true)
    public TicketAttachment download(Long ticketId, Long attachmentId, AppUser actor) {
        Ticket ticket = findTicketOrThrow(ticketId);
        assertCanAccess(ticket, actor);

        TicketAttachment attachment = attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment " + attachmentId + " not found"));
        if (!attachment.getTicket().getId().equals(ticketId)) {
            throw new ResourceNotFoundException("Attachment " + attachmentId + " not found");
        }
        return attachment;
    }

    private Ticket findTicketOrThrow(Long ticketId) {
        return ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket " + ticketId + " not found"));
    }

    private void assertCanAccess(Ticket ticket, AppUser actor) {
        if (actor.getRole() == Role.CUSTOMER && !ticket.getRequester().getId().equals(actor.getId())) {
            throw new AccessDeniedException("You can only manage attachments on your own tickets");
        }
    }

    private String originalFilenameOf(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename == null || filename.isBlank() ? "file" : filename;
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read uploaded file", e);
        }
    }
}
