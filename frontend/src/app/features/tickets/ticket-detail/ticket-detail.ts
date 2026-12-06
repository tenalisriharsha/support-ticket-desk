import { HttpErrorResponse, httpResource } from '@angular/common/http';
import { Component, computed, effect, inject, input, resource, signal } from '@angular/core';
import { FieldTree, FormField, required, schema, form } from '@angular/forms/signals';
import { API_BASE_URL } from '../../../core/api-config';
import { AuthService } from '../../../core/auth.service';
import { LookupService } from '../../../core/lookup.service';
import { TicketDetail as TicketDetailModel, TicketPriority, TicketStatus } from '../../../core/models';
import { TicketsApiService } from '../../../core/tickets-api.service';
import { PriorityBadgeComponent, SlaStatusBadgeComponent, StatusBadgeComponent } from '../../../shared/badge.component';
import { RelativeTimeComponent } from '../../../shared/relative-time.component';
import { SlaCountdownComponent } from '../../../shared/sla-countdown.component';

interface TicketEditModel {
  title: string;
  description: string;
  status: TicketStatus;
  priority: TicketPriority;
  categoryId: string;
  assigneeId: string;
  teamId: string;
}

interface CommentFormModel {
  body: string;
  internal: boolean;
}

const editSchema = schema<TicketEditModel>((path) => {
  required(path.title, { message: 'Title is required' });
  required(path.description, { message: 'Description is required' });
  required(path.categoryId, { message: 'Category is required' });
});

const commentSchema = schema<CommentFormModel>((path) => {
  required(path.body, { message: 'Comment cannot be empty' });
});

@Component({
  selector: 'app-ticket-detail',
  imports: [
    FormField,
    StatusBadgeComponent,
    PriorityBadgeComponent,
    SlaStatusBadgeComponent,
    RelativeTimeComponent,
    SlaCountdownComponent,
  ],
  templateUrl: './ticket-detail.html',
})
export class TicketDetailPage {
  private readonly ticketsApi = inject(TicketsApiService);
  private readonly lookupService = inject(LookupService);
  protected readonly auth = inject(AuthService);

  readonly id = input<string>();

  readonly statuses: TicketStatus[] = ['NEW', 'OPEN', 'PENDING_CUSTOMER', 'RESOLVED', 'CLOSED'];
  readonly priorities: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'];

  readonly ticketResource = httpResource<TicketDetailModel>(() => {
    const id = this.id();
    return id ? { url: `${API_BASE_URL}/api/tickets/${id}` } : undefined;
  });

  readonly categoriesResource = resource({ loader: () => this.lookupService.categories() });
  readonly teamsResource = resource({ loader: () => this.lookupService.teams() });
  readonly agentsResource = resource({ loader: () => this.lookupService.agents() });

  readonly canManage = computed(() => {
    const role = this.auth.currentUser()?.role;
    return role === 'AGENT' || role === 'MANAGER' || role === 'ADMIN';
  });

  readonly editModel = signal<TicketEditModel>({
    title: '',
    description: '',
    status: 'NEW',
    priority: 'LOW',
    categoryId: '',
    assigneeId: '',
    teamId: '',
  });
  readonly editForm: FieldTree<TicketEditModel> = form(this.editModel, editSchema);

  readonly commentModel = signal<CommentFormModel>({ body: '', internal: false });
  readonly commentForm: FieldTree<CommentFormModel> = form(this.commentModel, commentSchema);

  readonly saving = signal(false);
  readonly saveError = signal<string | null>(null);
  readonly commentSubmitting = signal(false);
  readonly commentError = signal<string | null>(null);

  readonly selectedFile = signal<File | null>(null);
  readonly uploading = signal(false);
  readonly uploadError = signal<string | null>(null);
  readonly downloadError = signal<string | null>(null);

  constructor() {
    effect(() => {
      if (!this.ticketResource.hasValue()) {
        return;
      }
      const ticket = this.ticketResource.value();
      this.editModel.set({
        title: ticket.title,
        description: ticket.description,
        status: ticket.status,
        priority: ticket.priority,
        categoryId: String(ticket.category.id),
        assigneeId: ticket.assignee ? String(ticket.assignee.id) : '',
        teamId: ticket.team ? String(ticket.team.id) : '',
      });
    });
  }

  async saveChanges(): Promise<void> {
    if (!this.ticketResource.hasValue() || !this.editForm().valid()) {
      return;
    }
    const ticket = this.ticketResource.value();
    this.saving.set(true);
    this.saveError.set(null);
    try {
      const value = this.editModel();
      await this.ticketsApi.update(ticket.id, {
        title: value.title,
        description: value.description,
        status: value.status,
        priority: value.priority,
        categoryId: value.categoryId ? Number(value.categoryId) : null,
        assigneeId: value.assigneeId ? Number(value.assigneeId) : null,
        teamId: value.teamId ? Number(value.teamId) : null,
        version: ticket.version,
      });
      this.ticketResource.reload();
    } catch (err) {
      if (err instanceof HttpErrorResponse && err.status === 409) {
        this.saveError.set('This ticket changed since you loaded it. Reloading the latest version.');
        this.ticketResource.reload();
      } else {
        this.saveError.set('Could not save changes.');
      }
    } finally {
      this.saving.set(false);
    }
  }

  async submitComment(): Promise<void> {
    if (!this.ticketResource.hasValue() || !this.commentForm().valid()) {
      return;
    }
    const ticket = this.ticketResource.value();
    this.commentSubmitting.set(true);
    this.commentError.set(null);
    try {
      const value = this.commentModel();
      await this.ticketsApi.addComment(ticket.id, {
        body: value.body,
        internal: this.canManage() ? value.internal : false,
      });
      this.commentModel.set({ body: '', internal: false });
      this.ticketResource.reload();
    } catch {
      this.commentError.set('Could not post the comment.');
    } finally {
      this.commentSubmitting.set(false);
    }
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.selectedFile.set(input.files?.[0] ?? null);
  }

  async uploadAttachment(): Promise<void> {
    const file = this.selectedFile();
    if (!this.ticketResource.hasValue() || !file) {
      return;
    }
    const ticket = this.ticketResource.value();
    this.uploading.set(true);
    this.uploadError.set(null);
    try {
      await this.ticketsApi.uploadAttachment(ticket.id, file);
      this.selectedFile.set(null);
      this.ticketResource.reload();
    } catch {
      this.uploadError.set('Could not upload this file.');
    } finally {
      this.uploading.set(false);
    }
  }

  async downloadAttachment(attachmentId: number, filename: string): Promise<void> {
    if (!this.ticketResource.hasValue()) {
      return;
    }
    const ticket = this.ticketResource.value();
    this.downloadError.set(null);
    try {
      const blob = await this.ticketsApi.downloadAttachment(ticket.id, attachmentId);
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = filename;
      link.click();
      URL.revokeObjectURL(url);
    } catch {
      this.downloadError.set('Could not download this file.');
    }
  }

  formatFileSize(sizeBytes: number): string {
    if (sizeBytes < 1024) {
      return `${sizeBytes} B`;
    }
    if (sizeBytes < 1024 * 1024) {
      return `${(sizeBytes / 1024).toFixed(1)} KB`;
    }
    return `${(sizeBytes / (1024 * 1024)).toFixed(1)} MB`;
  }
}
