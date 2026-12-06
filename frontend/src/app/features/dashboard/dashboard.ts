import { Component, computed, inject, resource } from '@angular/core';
import { DashboardApiService } from '../../core/dashboard-api.service';
import { PriorityCount, StatusCount, TicketPriority, TicketStatus } from '../../core/models';

const STATUS_COLORS: Record<TicketStatus, string> = {
  NEW: '#4338ca',
  OPEN: '#2563eb',
  PENDING_CUSTOMER: '#d97706',
  RESOLVED: '#16a34a',
  CLOSED: '#64748b',
};

const PRIORITY_COLORS: Record<TicketPriority, string> = {
  LOW: '#64748b',
  MEDIUM: '#0284c7',
  HIGH: '#f97316',
  URGENT: '#dc2626',
};

@Component({
  selector: 'app-dashboard',
  imports: [],
  templateUrl: './dashboard.html',
})
export class Dashboard {
  private readonly dashboardApi = inject(DashboardApiService);

  readonly snapshotResource = resource({ loader: () => this.dashboardApi.snapshot() });

  readonly maxStatusCount = computed(() => {
    const rows = this.snapshotResource.value()?.ticketsByStatus ?? [];
    return Math.max(1, ...rows.map((r) => r.count));
  });

  readonly maxPriorityCount = computed(() => {
    const rows = this.snapshotResource.value()?.openTicketsByPriority ?? [];
    return Math.max(1, ...rows.map((r) => r.count));
  });

  statusColor(status: TicketStatus): string {
    return STATUS_COLORS[status];
  }

  priorityColor(priority: TicketPriority): string {
    return PRIORITY_COLORS[priority];
  }

  statusLabel(status: TicketStatus): string {
    return status.replace('_', ' ');
  }

  barWidth(count: number, max: number): string {
    return `${Math.max(2, Math.round((count / max) * 100))}%`;
  }

  formatMinutes(minutes: number | null): string {
    if (minutes === null) {
      return '—';
    }
    const rounded = Math.round(minutes);
    const hours = Math.floor(rounded / 60);
    const mins = rounded % 60;
    if (hours === 0) {
      return `${mins}m`;
    }
    return `${hours}h ${mins}m`;
  }

  statusRows(): StatusCount[] {
    return this.snapshotResource.value()?.ticketsByStatus ?? [];
  }

  priorityRows(): PriorityCount[] {
    return this.snapshotResource.value()?.openTicketsByPriority ?? [];
  }
}
