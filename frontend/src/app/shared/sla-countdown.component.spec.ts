import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SlaCountdownComponent } from './sla-countdown.component';

describe('SlaCountdownComponent', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('renders the initial countdown label on init', () => {
    vi.setSystemTime(new Date('2026-01-01T12:00:00.000Z'));
    const fixture = TestBed.createComponent(SlaCountdownComponent);
    fixture.componentRef.setInput('dueAt', '2026-01-01T12:45:00.000Z');
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('due in 45m');
  });

  it('exposes the raw ISO due date as the title attribute', () => {
    vi.setSystemTime(new Date('2026-01-01T12:00:00.000Z'));
    const fixture = TestBed.createComponent(SlaCountdownComponent);
    fixture.componentRef.setInput('dueAt', '2026-01-01T12:45:00.000Z');
    fixture.detectChanges();

    const span = (fixture.nativeElement as HTMLElement).querySelector('span');
    expect(span?.getAttribute('title')).toBe('2026-01-01T12:45:00.000Z');
  });

  it('refreshes the label on its own as time passes', () => {
    vi.setSystemTime(new Date('2026-01-01T12:00:00.000Z'));
    const fixture = TestBed.createComponent(SlaCountdownComponent);
    fixture.componentRef.setInput('dueAt', '2026-01-01T12:45:00.000Z');
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('due in 45m');

    vi.advanceTimersByTime(60 * 60 * 1000); // one hour later, past the due date
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('15m overdue');
  });

  it('stops updating once destroyed', () => {
    vi.setSystemTime(new Date('2026-01-01T12:00:00.000Z'));
    const fixture = TestBed.createComponent(SlaCountdownComponent);
    fixture.componentRef.setInput('dueAt', '2026-01-01T12:45:00.000Z');
    fixture.detectChanges();

    fixture.destroy();

    expect(() => vi.advanceTimersByTime(300_000)).not.toThrow();
  });
});
