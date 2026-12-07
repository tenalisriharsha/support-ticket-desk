import { httpResource } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { API_BASE_URL } from '../../../core/api-config';
import { AuthService } from '../../../core/auth.service';
import { Page, TicketPriority, TicketStatus, TicketSummary } from '../../../core/models';
import { PriorityBadgeComponent, SlaStatusBadgeComponent, StatusBadgeComponent } from '../../../shared/badge.component';
import { RelativeTimeComponent } from '../../../shared/relative-time.component';
import { SlaCountdownComponent } from '../../../shared/sla-countdown.component';

const STATUSES: TicketStatus[] = ['NEW', 'OPEN', 'PENDING_CUSTOMER', 'RESOLVED', 'CLOSED'];
const PRIORITIES: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'];
const PAGE_SIZE = 10;

@Component({
  selector: 'app-ticket-list',
  imports: [
    RouterLink,
    StatusBadgeComponent,
    PriorityBadgeComponent,
    SlaStatusBadgeComponent,
    RelativeTimeComponent,
    SlaCountdownComponent,
  ],
  templateUrl: './ticket-list.html',
})
export class TicketList {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly statuses = STATUSES;
  readonly priorities = PRIORITIES;

  readonly statusFilter = signal<TicketStatus | ''>('');
  readonly priorityFilter = signal<TicketPriority | ''>('');
  readonly search = signal('');
  readonly page = signal(0);

  private readonly ticketsResource = httpResource<Page<TicketSummary>>(() => ({
    url: `${API_BASE_URL}/api/tickets`,
    params: {
      page: this.page(),
      size: PAGE_SIZE,
      sort: 'createdAt,desc',
      ...(this.statusFilter() ? { status: this.statusFilter() } : {}),
      ...(this.priorityFilter() ? { priority: this.priorityFilter() } : {}),
      ...(this.search().trim() ? { search: this.search().trim() } : {}),
    },
  }));

  readonly isLoading = this.ticketsResource.isLoading;
  private readonly page_ = computed(() =>
    this.ticketsResource.hasValue() ? this.ticketsResource.value() : undefined,
  );
  readonly tickets = computed(() => this.page_()?.content ?? []);
  readonly totalPages = computed(() => this.page_()?.totalPages ?? 0);
  readonly isFirstPage = computed(() => this.page_()?.first ?? true);
  readonly isLastPage = computed(() => this.page_()?.last ?? true);
  readonly loadError = this.ticketsResource.error;

  onSearchInput(value: string): void {
    this.search.set(value);
    this.page.set(0);
  }

  onStatusChange(value: string): void {
    this.statusFilter.set(value as TicketStatus | '');
    this.page.set(0);
  }

  onPriorityChange(value: string): void {
    this.priorityFilter.set(value as TicketPriority | '');
    this.page.set(0);
  }

  previousPage(): void {
    this.page.update((p) => Math.max(0, p - 1));
  }

  nextPage(): void {
    this.page.update((p) => p + 1);
  }

  openTicket(id: number): void {
    this.router.navigate(['/tickets', id]);
  }
}
