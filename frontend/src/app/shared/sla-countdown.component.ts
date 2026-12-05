import { Component, DestroyRef, OnInit, inject, input, signal } from '@angular/core';
import { formatCountdown } from './sla-countdown';

/**
 * Live-updating "due in 20m" / "3h overdue" label for an SLA due date, built on the
 * same signal + interval pattern as RelativeTimeComponent.
 */
@Component({
  selector: 'app-sla-countdown',
  template: `<span [title]="dueAt()">{{ label() }}</span>`,
})
export class SlaCountdownComponent implements OnInit {
  readonly dueAt = input.required<string>();

  private readonly tick = signal(Date.now());
  readonly label = signal('');

  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.updateLabel();
    const intervalId = setInterval(() => this.updateLabel(), 30_000);
    this.destroyRef.onDestroy(() => clearInterval(intervalId));
  }

  private updateLabel(): void {
    this.tick.set(Date.now());
    this.label.set(formatCountdown(this.dueAt(), new Date(this.tick())));
  }
}
