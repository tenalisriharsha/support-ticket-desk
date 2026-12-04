import { Component, DestroyRef, OnInit, inject, input, signal } from '@angular/core';
import { formatRelativeTime } from './relative-time';

/**
 * Live-updating "x minutes ago" label. Re-renders on an interval using a
 * plain signal tick rather than re-fetching data — the same pattern the
 * SLA countdown timers (later phase) will build on.
 */
@Component({
  selector: 'app-relative-time',
  template: `<span [title]="date()">{{ label() }}</span>`,
})
export class RelativeTimeComponent implements OnInit {
  readonly date = input.required<string>();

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
    this.label.set(formatRelativeTime(this.date(), new Date(this.tick())));
  }
}
