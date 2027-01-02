package com.supportdesk.backend.web;

import com.supportdesk.backend.domain.ActivityLog;
import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Category;
import com.supportdesk.backend.domain.Team;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketAttachment;
import com.supportdesk.backend.domain.TicketComment;
import com.supportdesk.backend.web.dto.ActivityLogDto;
import com.supportdesk.backend.web.dto.AttachmentDto;
import com.supportdesk.backend.web.dto.CategoryDto;
import com.supportdesk.backend.web.dto.CommentDto;
import com.supportdesk.backend.web.dto.SlaSummaryDto;
import com.supportdesk.backend.web.dto.TeamDto;
import com.supportdesk.backend.web.dto.TicketDetailDto;
import com.supportdesk.backend.web.dto.TicketSummaryDto;
import com.supportdesk.backend.web.dto.UserSummaryDto;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class TicketMapper {

    private static final Set<String> INTERNAL_ACTIVITY_ACTIONS = Set.of("SLA_BREACHED", "ESCALATED");

    public UserSummaryDto toUserSummary(AppUser user) {
        if (user == null) {
            return null;
        }
        return new UserSummaryDto(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }

    public TeamDto toTeamDto(Team team) {
        if (team == null) {
            return null;
        }
        return new TeamDto(team.getId(), team.getName(), team.getDescription());
    }

    public CategoryDto toCategoryDto(Category category) {
        if (category == null) {
            return null;
        }
        return new CategoryDto(category.getId(), category.getName(), category.getDescription());
    }

    public TicketSummaryDto toSummary(Ticket ticket) {
        return toSummary(ticket, null);
    }

    public TicketSummaryDto toSummary(Ticket ticket, SlaSummaryDto sla) {
        return new TicketSummaryDto(
                ticket.getId(),
                ticket.getTitle(),
                ticket.getStatus(),
                ticket.getPriority(),
                toCategoryDto(ticket.getCategory()),
                toUserSummary(ticket.getRequester()),
                toUserSummary(ticket.getAssignee()),
                toTeamDto(ticket.getTeam()),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                sla);
    }

    public CommentDto toCommentDto(TicketComment comment) {
        return new CommentDto(
                comment.getId(),
                toUserSummary(comment.getAuthor()),
                comment.getBody(),
                comment.isInternal(),
                comment.getCreatedAt());
    }

    public AttachmentDto toAttachmentDto(TicketAttachment attachment) {
        return new AttachmentDto(
                attachment.getId(),
                attachment.getFilename(),
                attachment.getContentType(),
                attachment.getSizeBytes(),
                toUserSummary(attachment.getUploadedBy()),
                attachment.getCreatedAt());
    }

    public ActivityLogDto toActivityLogDto(ActivityLog log) {
        return new ActivityLogDto(log.getId(), toUserSummary(log.getActor()), log.getAction(), log.getDetails(),
                log.getCreatedAt());
    }

    /**
     * Builds the detail view. Comments flagged internal and internal/system activity
     * entries (SLA breaches, escalations) are stripped out unless
     * {@code includeInternalComments} is true, so customers never see agent-only notes
     * or staff-only mechanics.
     */
    public TicketDetailDto toDetail(
            Ticket ticket,
            List<TicketComment> comments,
            List<TicketAttachment> attachments,
            List<ActivityLog> activity,
            boolean includeInternalComments) {
        return toDetail(ticket, comments, attachments, activity, includeInternalComments, null);
    }

    public TicketDetailDto toDetail(
            Ticket ticket,
            List<TicketComment> comments,
            List<TicketAttachment> attachments,
            List<ActivityLog> activity,
            boolean includeInternalComments,
            SlaSummaryDto sla) {
        List<CommentDto> commentDtos = comments.stream()
                .filter(c -> includeInternalComments || !c.isInternal())
                .map(this::toCommentDto)
                .toList();
        List<AttachmentDto> attachmentDtos = attachments.stream().map(this::toAttachmentDto).toList();
        List<ActivityLogDto> activityDtos = activity.stream()
                .filter(a -> includeInternalComments || !INTERNAL_ACTIVITY_ACTIONS.contains(a.getAction()))
                .map(this::toActivityLogDto)
                .toList();

        return new TicketDetailDto(
                ticket.getId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getStatus(),
                ticket.getPriority(),
                toCategoryDto(ticket.getCategory()),
                toUserSummary(ticket.getRequester()),
                toUserSummary(ticket.getAssignee()),
                toTeamDto(ticket.getTeam()),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getVersion(),
                commentDtos,
                attachmentDtos,
                activityDtos,
                sla);
    }
}
