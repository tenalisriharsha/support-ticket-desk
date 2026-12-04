package com.supportdesk.backend.web;

import com.supportdesk.backend.security.AppUserPrincipal;
import com.supportdesk.backend.service.CommentService;
import com.supportdesk.backend.web.dto.CommentCreateRequest;
import com.supportdesk.backend.web.dto.CommentDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets/{ticketId}/comments")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @PostMapping
    public ResponseEntity<CommentDto> addComment(
            @PathVariable Long ticketId,
            @Valid @RequestBody CommentCreateRequest request,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        CommentDto created = commentService.addComment(ticketId, request, principal.getAppUser());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
