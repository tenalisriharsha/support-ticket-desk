import { Component, computed, input } from '@angular/core';

@Component({
  selector: 'app-status-badge',
  template: `<span class="badge" [class]="'badge--status-' + value().toLowerCase()">{{ label() }}</span>`,
  styles: [
    `
      .badge {
        display: inline-block;
        padding: 0.2rem 0.6rem;
        border-radius: 999px;
        font-size: 0.75rem;
        font-weight: 600;
        text-transform: uppercase;
        letter-spacing: 0.02em;
        white-space: nowrap;
      }
      .badge--status-new {
        background: #e0e7ff;
        color: #3730a3;
      }
      .badge--status-open {
        background: #dbeafe;
        color: #1e40af;
      }
      .badge--status-pending_customer {
        background: #fef3c7;
        color: #92400e;
      }
      .badge--status-resolved {
        background: #dcfce7;
        color: #166534;
      }
      .badge--status-closed {
        background: #e5e7eb;
        color: #374151;
      }
    `,
  ],
})
export class StatusBadgeComponent {
  readonly value = input.required<string>();
  readonly label = computed(() => this.value().replace('_', ' '));
}

@Component({
  selector: 'app-priority-badge',
  template: `<span class="badge" [class]="'badge--priority-' + value().toLowerCase()">{{ value() }}</span>`,
  styles: [
    `
      .badge {
        display: inline-block;
        padding: 0.2rem 0.6rem;
        border-radius: 999px;
        font-size: 0.75rem;
        font-weight: 600;
        text-transform: uppercase;
        letter-spacing: 0.02em;
        white-space: nowrap;
      }
      .badge--priority-low {
        background: #f1f5f9;
        color: #475569;
      }
      .badge--priority-medium {
        background: #e0f2fe;
        color: #075985;
      }
      .badge--priority-high {
        background: #ffedd5;
        color: #9a3412;
      }
      .badge--priority-urgent {
        background: #fee2e2;
        color: #991b1b;
      }
    `,
  ],
})
export class PriorityBadgeComponent {
  readonly value = input.required<string>();
}

@Component({
  selector: 'app-sla-status-badge',
  template: `<span class="badge" [class]="'badge--sla-' + value().toLowerCase()">{{ label() }}</span>`,
  styles: [
    `
      .badge {
        display: inline-block;
        padding: 0.2rem 0.6rem;
        border-radius: 999px;
        font-size: 0.75rem;
        font-weight: 600;
        text-transform: uppercase;
        letter-spacing: 0.02em;
        white-space: nowrap;
      }
      .badge--sla-on_track {
        background: #dcfce7;
        color: #166534;
      }
      .badge--sla-warning {
        background: #fef3c7;
        color: #92400e;
      }
      .badge--sla-paused {
        background: #e5e7eb;
        color: #374151;
      }
      .badge--sla-breached {
        background: #fee2e2;
        color: #991b1b;
      }
      .badge--sla-met {
        background: #dbeafe;
        color: #1e40af;
      }
    `,
  ],
})
export class SlaStatusBadgeComponent {
  readonly value = input.required<string>();
  readonly label = computed(() => this.value().replace('_', ' '));
}
